package org.tp.tcdex.echo;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.tp.tcdex.chain.ElementActionType;
import org.tp.tcdex.chain.ElementCombatEvents;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 元素残响：元素攻击会在目标位置留下残响，后续攻击可引爆造成额外元素伤害。
 *
 * <p><b>存储</b>：按维度 key 分桶的服务端全局表；{@link #clearDimension} 在维度卸载 /
 * 服务端停止时清理，避免跨存档残留（见 {@link ElementalEchoEvents}）。</p>
 *
 * <p><b>tick 结算</b>：残响是可变对象（{@link Echo}），每 tick 原地递减剩余时间。
 * 旧实现用不可变 record + 「iterator.remove() 后 list.add()」重建，会在同维度存在
 * 两个以上残响时抛 {@link java.util.ConcurrentModificationException}（同一 list 在
 * 迭代期间被结构性修改两次）——那是必然崩服的路径，已彻底移除。</p>
 */
public final class ElementalEchoManager {

    /** 残响默认存活时间（tick，5 秒） */
    public static final int DEFAULT_DURATION = 100;
    /** 引爆判定半径（格） */
    private static final double DETONATE_RADIUS = 2.0;
    /** 单个残响引爆的元素伤害 */
    private static final float ECHO_DAMAGE = 6.0f;
    /** 残响引爆的波及半径（格） */
    private static final double EXPLODE_RADIUS = 2.0;
    /** 临期阈值（tick）：进入后加速闪烁，提示可引爆窗口即将关闭 */
    private static final int EXPIRING_TICKS = 20;
    /** 单维度残响上限：防止刷怪塔/AOE 洪泛把表撑爆 */
    private static final int MAX_PER_DIMENSION = 512;

    private static final Map<ResourceKey<Level>, List<Echo>> ECHOES = new HashMap<>();

    private ElementalEchoManager() {
    }

    /** 一个元素残响（可变：剩余时间原地递减，避免每 tick 重建列表） */
    private static final class Echo {
        final BlockPos pos;
        final Element element;
        int remainingTicks;

        Echo(BlockPos pos, Element element, int remainingTicks) {
            this.pos = pos;
            this.element = element;
            this.remainingTicks = remainingTicks;
        }
    }

    /** 对外只读视图：位置 + 元素 + 剩余时间 */
    public record EchoView(BlockPos pos, Element element, int remainingTicks) {
    }

    /** 添加一个元素残响（同位置同元素则刷新时长，不重复堆叠） */
    public static void addEcho(Level level, BlockPos pos, Element element, int duration) {
        if (level.isClientSide || element == null) {
            return;
        }
        List<Echo> list = ECHOES.computeIfAbsent(level.dimension(), k -> new ArrayList<>());
        BlockPos immutable = pos.immutable();
        for (Echo echo : list) {
            if (echo.pos.equals(immutable) && element.equals(echo.element)) {
                echo.remainingTicks = Math.max(echo.remainingTicks, Math.max(1, duration));
                return;
            }
        }
        if (list.size() >= MAX_PER_DIMENSION) {
            list.remove(0); // 最旧的先让位
        }
        list.add(new Echo(immutable, element, Math.max(1, duration)));
    }

    /** 每 tick 更新残响：原地递减、过期移除、播放提示粒子 */
    public static void tick(Level level) {
        if (level.isClientSide) {
            return;
        }
        List<Echo> list = ECHOES.get(level.dimension());
        if (list == null || list.isEmpty()) {
            return;
        }
        ServerLevel serverLevel = level instanceof ServerLevel sl ? sl : null;
        long now = level.getGameTime();
        Iterator<Echo> it = list.iterator();
        while (it.hasNext()) {
            Echo echo = it.next();
            if (--echo.remainingTicks <= 0) {
                it.remove();
                continue;
            }
            if (serverLevel != null) {
                playAmbient(serverLevel, echo, now);
            }
        }
        if (list.isEmpty()) {
            ECHOES.remove(level.dimension());
        }
    }

    /** 残响存续演出：小立柱悬浮标识；临期加速闪烁 */
    private static void playAmbient(ServerLevel level, Echo echo, long now) {
        boolean expiring = echo.remainingTicks <= EXPIRING_TICKS;
        if (now % (expiring ? 5 : 10) == 0) {
            level.sendParticles(echo.element.getParticle(),
                    echo.pos.getX() + 0.5, echo.pos.getY() + 0.9, echo.pos.getZ() + 0.5,
                    expiring ? 4 : 2, 0.12, 0.35, 0.12, 0.005);
        }
        if (!expiring && now % 40 == 0) {
            level.sendParticles(ParticleTypes.END_ROD,
                    echo.pos.getX() + 0.5, echo.pos.getY() + 1.1, echo.pos.getZ() + 0.5,
                    1, 0.05, 0.1, 0.05, 0.001);
        }
    }

    /**
     * 引爆目标附近的元素残响。
     *
     * @return 引爆数量
     */
    public static int detonateNear(Level level, BlockPos pos, @Nullable LivingEntity attacker) {
        if (level.isClientSide) {
            return 0;
        }
        List<Echo> list = ECHOES.get(level.dimension());
        if (list == null || list.isEmpty()) {
            return 0;
        }
        double radiusSqr = DETONATE_RADIUS * DETONATE_RADIUS;
        List<Echo> detonated = new ArrayList<>();
        Iterator<Echo> it = list.iterator();
        while (it.hasNext()) {
            Echo echo = it.next();
            if (echo.pos.distSqr(pos) <= radiusSqr) {
                detonated.add(echo);
                it.remove();
            }
        }
        if (detonated.isEmpty()) {
            return 0;
        }
        for (Echo echo : detonated) {
            explode(level, echo, attacker);
        }
        // 元素残响引爆计入玩家连携链（同元素只上报一次）
        if (attacker instanceof Player player) {
            Set<Element> elements = new HashSet<>();
            for (Echo echo : detonated) {
                elements.add(echo.element);
            }
            for (Element element : elements) {
                ElementCombatEvents.report(player, element, ElementActionType.ECHO, null);
            }
        }
        return detonated.size();
    }

    /** 清除某范围内的元素残响（用于原命崩解清场） */
    public static void clearNear(Level level, BlockPos pos, double radius) {
        if (level.isClientSide) {
            return;
        }
        List<Echo> list = ECHOES.get(level.dimension());
        if (list == null || list.isEmpty()) {
            return;
        }
        double radiusSqr = radius * radius;
        list.removeIf(echo -> echo.pos.distSqr(pos) <= radiusSqr);
        if (list.isEmpty()) {
            ECHOES.remove(level.dimension());
        }
    }

    /** 维度卸载 / 服务端停止时清理该维度的残响，避免跨存档残留 */
    public static void clearDimension(ResourceKey<Level> dimension) {
        ECHOES.remove(dimension);
    }

    /** 清空全部残响（服务端停止） */
    public static void clearAll() {
        ECHOES.clear();
    }

    /** 查询某维度当前残响（只读快照，调试/附属用） */
    public static List<EchoView> snapshot(ResourceKey<Level> dimension) {
        List<Echo> list = ECHOES.get(dimension);
        if (list == null) {
            return List.of();
        }
        List<EchoView> views = new ArrayList<>(list.size());
        for (Echo echo : list) {
            views.add(new EchoView(echo.pos, echo.element, echo.remainingTicks));
        }
        return views;
    }

    /** 单个残响引爆：元素伤害 AOE + 演出 */
    private static void explode(Level level, Echo echo, @Nullable LivingEntity attacker) {
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(echo.element.getParticle(),
                    echo.pos.getX() + 0.5, echo.pos.getY() + 0.5, echo.pos.getZ() + 0.5,
                    20, 0.5, 0.5, 0.5, 0.1);
        }
        level.playSound(null, echo.pos.getX(), echo.pos.getY(), echo.pos.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.7F, 1.2F);

        AABB box = new AABB(echo.pos).inflate(EXPLODE_RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != attacker && e.isAlive() && !(e instanceof Player))) {
            // 无归属残响（环境触发）退回魔法伤害，避免 null 攻击者导致的伤害源构造失败；
            // 有归属时用派生元素伤害——残响引爆是元素系统派生伤害，不应再次触发元素反应。
            target.hurt(attacker != null
                            ? ModDamageSources.derivedElement(attacker, echo.element)
                            : target.damageSources().magic(),
                    ECHO_DAMAGE);
            target.invulnerableTime = 0;
        }
    }
}
