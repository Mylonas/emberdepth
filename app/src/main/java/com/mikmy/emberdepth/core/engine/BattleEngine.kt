package com.mikmy.emberdepth.core.engine

import com.mikmy.emberdepth.core.model.ActiveSkill
import com.mikmy.emberdepth.core.model.BigNum
import com.mikmy.emberdepth.core.model.Element
import com.mikmy.emberdepth.core.model.Enemy
import com.mikmy.emberdepth.core.model.HeroDef
import com.mikmy.emberdepth.core.model.HeroState
import com.mikmy.emberdepth.core.model.Role
import com.mikmy.emberdepth.core.model.Skills
import com.mikmy.emberdepth.core.model.Stats
import kotlin.random.Random

class BattleEngine {

    data class BattleHero(
        val def: HeroDef,
        val state: HeroState,
        var stats: Stats,
        var currentHp: BigNum,
        var attackTimer: Float = 0f,
        var healTimer: Float = 0f,
        val slot: Int,
        val skill: ActiveSkill = Skills.forRole(def.role, def.element),
        var skillCooldown: Float = 0f,
        var shieldTimer: Float = 0f,
        var atkBoostTimer: Float = 0f
    ) {
        val alive get() = currentHp > BigNum.ZERO
        val element get() = def.element
        val skillReady get() = skillCooldown <= 0f && alive
    }

    data class BattleEvent(
        val type: EventType,
        val sourceSlot: Int = -1,
        val targetIndex: Int = -1,
        val damage: BigNum = BigNum.ZERO,
        val goldEarned: BigNum = BigNum.ZERO,
        val floor: Int = 0,
        val isBoss: Boolean = false,
        val materials: List<LootGenerator.MaterialReward> = emptyList(),
        val element: Element? = null
    )

    enum class EventType {
        HERO_ATTACK, ENEMY_ATTACK, ENEMY_KILLED, FLOOR_CLEARED,
        HERO_DIED, PARTY_WIPED, HERO_HEAL, SKILL_USED
    }

    /** Guards battle state shared by the render thread and the main thread. */
    val lock = Any()

    private val events = mutableListOf<BattleEvent>()
    private val rng = Random(System.nanoTime())

    var heroes = emptyList<BattleHero>()
        private set
    var enemies = mutableListOf<Enemy>()
        private set
    var currentFloor = 1
        private set
    var enemyIndex = 0
        private set

    var playerTarget: Int = -1

    private var enemyAttackTimer = 0f
    private var goldMultiplier = 1.0
    private var damageMultiplier = 1.0

    fun init(
        heroDefs: List<Pair<HeroDef, HeroState>>,
        gearLookup: (HeroState) -> List<com.mikmy.emberdepth.core.model.Gear>,
        startFloor: Int,
        goldMult: Double = 1.0,
        damageMult: Double = 1.0,
        hpMult: Double = 1.0
    ): Unit = synchronized(lock) {
        currentFloor = startFloor
        goldMultiplier = goldMult
        damageMultiplier = damageMult

        heroes = heroDefs
            .filter { it.second.formationSlot != null }
            .map { (def, state) ->
                val gear = gearLookup(state)
                val base = state.effectiveStats(def, gear)
                val stats = if (hpMult != 1.0) base.copy(hp = base.hp * hpMult) else base
                BattleHero(
                    def = def,
                    state = state,
                    stats = stats,
                    currentHp = stats.hp,
                    slot = state.formationSlot!!
                )
            }

        spawnFloor()
    }

    /** Everything a frame draws, copied so that drawing needs no lock. */
    data class Snapshot(
        val heroes: List<BattleHero>,
        val enemies: List<Enemy>,
        val enemyIndex: Int,
        val floor: Int
    )

    /**
     * One frame: advances the battle and handles its events under [lock], then
     * calls [draw] without it. Drawing takes most of a frame, and the main
     * thread must never wait that long for the lock.
     */
    fun frame(dt: Float, onEvents: (List<BattleEvent>) -> Unit, draw: (Snapshot) -> Unit) {
        val snapshot = synchronized(lock) {
            update(dt)
            val pending = consumeEvents()
            if (pending.isNotEmpty()) onEvents(pending)
            Snapshot(heroes.map { it.copy() }, enemies.toList(), enemyIndex, currentFloor)
        }
        draw(snapshot)
    }

    fun consumeEvents(): List<BattleEvent> {
        val copy = events.toList()
        events.clear()
        return copy
    }

    fun update(dt: Float) {
        if (heroes.none { it.alive }) return
        val effectiveIndex = resolveTarget()
        val currentEnemy = enemies.getOrNull(effectiveIndex) ?: return

        for (hero in heroes) {
            if (!hero.alive) continue
            if (hero.skillCooldown > 0f) hero.skillCooldown -= dt
            if (hero.shieldTimer > 0f) hero.shieldTimer -= dt
            if (hero.atkBoostTimer > 0f) hero.atkBoostTimer -= dt
        }

        for (hero in heroes) {
            if (!hero.alive) continue
            hero.attackTimer += dt * hero.stats.spd.toFloat()
            val interval = Tuning.ATTACK_INTERVAL_BASE.toFloat()
            if (hero.attackTimer >= interval) {
                hero.attackTimer -= interval
                attackEnemy(hero, currentEnemy, effectiveIndex)
            }
        }

        for (hero in heroes) {
            if (!hero.alive || hero.def.role != Role.SUPPORT) continue
            hero.healTimer += dt * hero.stats.spd.toFloat()
            val healInterval = Tuning.ATTACK_INTERVAL_BASE.toFloat() * 1.5f
            if (hero.healTimer >= healInterval) {
                hero.healTimer -= healInterval
                healLowestAlly(hero)
            }
        }

        enemyAttackTimer += dt
        val enemyInterval = Tuning.ATTACK_INTERVAL_BASE.toFloat() * 1.2f
        if (enemyAttackTimer >= enemyInterval) {
            enemyAttackTimer -= enemyInterval
            enemyAttacksParty(currentEnemy)
        }
    }

    private fun resolveTarget(): Int {
        if (playerTarget >= 0 && playerTarget < enemies.size) {
            val target = enemies[playerTarget]
            if (target.hp > BigNum.ZERO) return playerTarget
        }
        playerTarget = -1
        return enemyIndex
    }

    fun setTarget(index: Int) {
        if (index in enemies.indices && enemies[index].hp > BigNum.ZERO) {
            playerTarget = index
        }
    }

    fun useSkill(slot: Int) {
        val hero = heroes.find { it.slot == slot } ?: return
        if (!hero.skillReady) return
        hero.skillCooldown = hero.skill.cooldownSec

        when (hero.skill.id) {
            "shield_wall" -> {
                hero.shieldTimer = 4f
                events.add(BattleEvent(type = EventType.SKILL_USED, sourceSlot = slot))
            }
            "flame_burst" -> {
                for ((i, enemy) in enemies.withIndex()) {
                    if (enemy.hp <= BigNum.ZERO) continue
                    val damage = hero.stats.atk * 3.0 * damageMultiplier
                    val newHp = enemy.hp - damage
                    val updated = enemy.copy(hp = if (newHp < BigNum.ZERO) BigNum.ZERO else newHp)
                    enemies[i] = updated
                    events.add(BattleEvent(
                        type = EventType.HERO_ATTACK, sourceSlot = slot,
                        targetIndex = i, damage = damage
                    ))
                    if (updated.hp <= BigNum.ZERO) onEnemyKilled(updated, i)
                }
                events.add(BattleEvent(type = EventType.SKILL_USED, sourceSlot = slot))
            }
            "gale_strike" -> {
                val idx = resolveTarget()
                val target = enemies.getOrNull(idx) ?: return
                val damage = hero.stats.atk * 5.0 * damageMultiplier
                val newHp = target.hp - damage
                val updated = target.copy(hp = if (newHp < BigNum.ZERO) BigNum.ZERO else newHp)
                enemies[idx] = updated
                events.add(BattleEvent(
                    type = EventType.HERO_ATTACK, sourceSlot = slot,
                    targetIndex = idx, damage = damage
                ))
                if (updated.hp <= BigNum.ZERO) onEnemyKilled(updated, idx)
                events.add(BattleEvent(type = EventType.SKILL_USED, sourceSlot = slot))
            }
            "shadow_fang" -> {
                val idx = resolveTarget()
                val target = enemies.getOrNull(idx) ?: return
                val damage = hero.stats.atk * 4.0 * damageMultiplier
                val newHp = target.hp - damage
                val updated = target.copy(hp = if (newHp < BigNum.ZERO) BigNum.ZERO else newHp)
                enemies[idx] = updated
                events.add(BattleEvent(
                    type = EventType.HERO_ATTACK, sourceSlot = slot,
                    targetIndex = idx, damage = damage
                ))
                if (updated.hp <= BigNum.ZERO) onEnemyKilled(updated, idx)
                events.add(BattleEvent(type = EventType.SKILL_USED, sourceSlot = slot))
            }
            "healing_wave" -> {
                for (ally in heroes) {
                    if (!ally.alive) continue
                    val heal = ally.stats.hp * 0.4
                    ally.currentHp = (ally.currentHp + heal).let {
                        if (it > ally.stats.hp) ally.stats.hp else it
                    }
                    events.add(BattleEvent(
                        type = EventType.HERO_HEAL, sourceSlot = slot,
                        targetIndex = ally.slot, damage = heal
                    ))
                }
                events.add(BattleEvent(type = EventType.SKILL_USED, sourceSlot = slot))
            }
            "radiant_blessing" -> {
                for (ally in heroes) {
                    if (!ally.alive) continue
                    val heal = ally.stats.hp * 0.4
                    ally.currentHp = (ally.currentHp + heal).let {
                        if (it > ally.stats.hp) ally.stats.hp else it
                    }
                    ally.atkBoostTimer = 3f
                    events.add(BattleEvent(
                        type = EventType.HERO_HEAL, sourceSlot = slot,
                        targetIndex = ally.slot, damage = heal
                    ))
                }
                events.add(BattleEvent(type = EventType.SKILL_USED, sourceSlot = slot))
            }
        }
    }

    private fun attackEnemy(hero: BattleHero, enemy: Enemy, targetIdx: Int = enemyIndex) {
        val boostMult = if (hero.atkBoostTimer > 0f) 1.5 else 1.0
        val damage = DamageCalc.calculate(
            hero.stats, hero.element,
            Stats(def = enemy.def), enemy.element,
            damageMultiplier * boostMult
        )
        val newHp = enemy.hp - damage
        val updatedEnemy = enemy.copy(hp = if (newHp < BigNum.ZERO) BigNum.ZERO else newHp)
        enemies[targetIdx] = updatedEnemy

        events.add(BattleEvent(
            type = EventType.HERO_ATTACK,
            sourceSlot = hero.slot,
            targetIndex = targetIdx,
            damage = damage
        ))

        if (updatedEnemy.hp <= BigNum.ZERO) {
            onEnemyKilled(updatedEnemy, targetIdx)
        }
    }

    private fun onEnemyKilled(enemy: Enemy, killedIndex: Int = enemyIndex) {
        val gold = LootGenerator.rollGoldReward(currentFloor, enemy.isBoss, goldMultiplier)
        val materials = LootGenerator.rollMaterials(enemy.lootTable, rng)

        events.add(BattleEvent(
            type = EventType.ENEMY_KILLED,
            targetIndex = killedIndex,
            goldEarned = gold,
            materials = materials,
            isBoss = enemy.isBoss,
            floor = currentFloor,
            element = enemy.element
        ))

        advanceEnemyIndex()

        if (enemies.none { it.hp > BigNum.ZERO }) {
            events.add(BattleEvent(
                type = EventType.FLOOR_CLEARED,
                floor = currentFloor,
                isBoss = currentFloor % Tuning.BOSS_INTERVAL == 0
            ))
            currentFloor++
            spawnFloor()
        }
    }

    private fun advanceEnemyIndex() {
        while (enemyIndex < enemies.size && enemies[enemyIndex].hp <= BigNum.ZERO) {
            enemyIndex++
        }
    }

    private fun enemyAttacksParty(enemy: Enemy) {
        val target = pickTarget() ?: return
        var damage = DamageCalc.calculate(
            Stats(atk = enemy.atk), enemy.element,
            target.stats, target.element
        )
        if (target.shieldTimer > 0f) damage = damage * 0.2
        target.currentHp = target.currentHp - damage
        if (target.currentHp < BigNum.ZERO) target.currentHp = BigNum.ZERO

        events.add(BattleEvent(
            type = EventType.ENEMY_ATTACK,
            targetIndex = target.slot,
            damage = damage
        ))

        if (!target.alive) {
            events.add(BattleEvent(type = EventType.HERO_DIED, sourceSlot = target.slot))
            if (heroes.none { it.alive }) {
                events.add(BattleEvent(type = EventType.PARTY_WIPED, floor = currentFloor))
            }
        }
    }

    private fun pickTarget(): BattleHero? {
        val alive = heroes.filter { it.alive }
        if (alive.isEmpty()) return null
        val tanks = alive.filter { it.def.role == Role.TANK }
        if (tanks.isNotEmpty() && rng.nextFloat() < 0.7f) {
            return tanks[rng.nextInt(tanks.size)]
        }
        val frontRow = alive.filter { it.slot < 2 }
        if (frontRow.isNotEmpty()) return frontRow[rng.nextInt(frontRow.size)]
        return alive[rng.nextInt(alive.size)]
    }

    private fun spawnFloor() {
        enemyIndex = 0
        playerTarget = -1
        enemyAttackTimer = 0f
        val count = if (currentFloor % Tuning.BOSS_INTERVAL == 0) 1 else Tuning.ENEMIES_PER_FLOOR
        enemies = (0 until count).map { i ->
            if (count == 1) {
                EnemyFactory.create(currentFloor, rng.nextLong())
            } else {
                EnemyFactory.create(currentFloor, rng.nextLong()).copy(isBoss = false)
            }
        }.toMutableList()

        for (hero in heroes) {
            if (!hero.alive) {
                hero.currentHp = hero.stats.hp * 0.3
            }
        }
    }

    private fun healLowestAlly(support: BattleHero) {
        val wounded = heroes.filter { it.alive && it.currentHp < it.stats.hp }
        if (wounded.isEmpty()) return
        val target = wounded.minByOrNull {
            val d = it.stats.hp.toDouble()
            if (d == 0.0) 0.0 else it.currentHp.toDouble() / d
        }!!
        val healAmount = support.stats.atk * 0.5
        target.currentHp = (target.currentHp + healAmount).let {
            if (it > target.stats.hp) target.stats.hp else it
        }
        events.add(BattleEvent(
            type = EventType.HERO_HEAL,
            sourceSlot = support.slot,
            targetIndex = target.slot,
            damage = healAmount
        ))
    }

    fun refreshHeroStats(slot: Int, newStats: Stats) {
        synchronized(lock) {
            val hero = heroes.find { it.slot == slot } ?: return
            val oldHp = hero.stats.hp.toDouble()
            val hpRatio = if (oldHp == 0.0) 1.0 else (hero.currentHp.toDouble() / oldHp).coerceIn(0.0, 1.0)
            hero.stats = newStats
            hero.currentHp = newStats.hp * hpRatio
        }
    }

    fun healParty(fraction: Double = 1.0) {
        for (hero in heroes) {
            hero.currentHp = hero.stats.hp * fraction
        }
    }

    fun dropFloor() {
        if (currentFloor > 1) currentFloor--
    }
}
