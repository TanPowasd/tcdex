package org.tp.tcdex.domain.light;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.core.debug.TcdexDebug;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 命运2 风格光等差伤害修正曲线（支持附属 Mod 额外伤害修正器注册）。
 */
public final class LightDamageCurve {

    public interface DamageModifierProvider {
        default float modifyDealtDamage(float multiplier, int attackerLight, int defenderLight) { return multiplier; }
        default float modifyTakenDamage(float multiplier, int attackerLight, int defenderLight) { return multiplier; }
    }

    private static final List<DamageModifierProvider> PROVIDERS = new CopyOnWriteArrayList<>();

    private LightDamageCurve() {
    }

    public static void registerDamageModifierProvider(DamageModifierProvider provider) {
        if (provider != null && !PROVIDERS.contains(provider)) {
            PROVIDERS.add(provider);
        }
    }

    public static boolean isDebugEnabled() {
        return TcdexDebug.isLightDebugEnabled(ConfigSnapshot.get().light().debugLightDamage());
    }

    public static float getDealtMultiplier(int attackerLight, int defenderLight) {
        ConfigSnapshot.LightSettings cfg = ConfigSnapshot.get().light();
        float delta = attackerLight - defenderLight;
        float mult = delta >= 0.0f
                ? 1.0f + Math.min(delta, cfg.dealtOverCap()) * cfg.dealtOverStep()
                : Math.max(cfg.dealtUnderMin(), 1.0f + delta * cfg.dealtUnderStep());
        for (DamageModifierProvider provider : PROVIDERS) {
            mult = provider.modifyDealtDamage(mult, attackerLight, defenderLight);
        }
        return mult;
    }

    public static float getTakenMultiplier(int attackerLight, int defenderLight) {
        ConfigSnapshot.LightSettings cfg = ConfigSnapshot.get().light();
        float delta = attackerLight - defenderLight;
        float mult = delta >= 0.0f
                ? Math.min(cfg.takenUnderCap(), 1.0f + delta * cfg.takenUnderStep())
                : Math.max(cfg.takenOverMin(), 1.0f + delta * cfg.takenOverStep());
        for (DamageModifierProvider provider : PROVIDERS) {
            mult = provider.modifyTakenDamage(mult, attackerLight, defenderLight);
        }
        return mult;
    }

    public static float applyCombatScaling(LivingEntity attacker, LivingEntity target, float amount) {
        if (amount <= 0.0f) {
            return amount;
        }
        if (target instanceof Player targetPlayer && !(attacker instanceof Player)) {
            int playerLight = EquipmentLightEvaluator.getPlayerArmorLightLevel(targetPlayer);
            int monsterLight = WorldLightField.getMonsterLightLevel(attacker);
            float mult = getTakenMultiplier(monsterLight, playerLight);
            float scaled = amount * mult;
            if (isDebugEnabled()) {
                targetPlayer.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                        "[光等调试] 怪物攻击玩家 | %s → %s | 怪物光等 %d vs 玩家护甲光等 %d | 修正 ×%.2f | %.2f → %.2f",
                        attacker.getDisplayName().getString(), targetPlayer.getDisplayName().getString(),
                        monsterLight, playerLight, mult, amount, scaled)));
            }
            return scaled;
        }
        if (attacker instanceof Player attackerPlayer && !(target instanceof Player)) {
            int attackLight = EquipmentLightEvaluator.getPlayerAttackLightLevel(attackerPlayer);
            int monsterLight = WorldLightField.getMonsterLightLevel(target);
            float mult = getDealtMultiplier(attackLight, monsterLight);
            float scaled = amount * mult;
            if (isDebugEnabled()) {
                attackerPlayer.sendSystemMessage(Component.literal(Component.literal(String.format(Locale.ROOT,
                        "[光等调试] 玩家攻击怪物 | %s → %s | 攻击光等 %d vs 怪物光等 %d | 修正 ×%.2f | %.2f → %.2f",
                        attackerPlayer.getDisplayName().getString(), target.getDisplayName().getString(),
                        attackLight, monsterLight, mult, amount, scaled)).getString()));
            }
            return scaled;
        }
        return amount;
    }
}
