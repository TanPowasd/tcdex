package org.tp.tcdex.api.spi;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.tp.tcdex.api.chain.ElementActionType;
import org.tp.tcdex.api.element.Element;

import javax.annotation.Nullable;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 外部 Mod 攻击/法术元素化扩展点（供冰与火、铁魔法及附属 Mod 统一接入核心战斗管线）。
 */
@FunctionalInterface
public interface ExternalAttackResolver {

    record ResolvedExternalAttack(
            Element element,
            float stackScale,
            ElementActionType actionType,
            boolean damagesShield
    ) {}

    List<ExternalAttackResolver> RESOLVERS = new CopyOnWriteArrayList<>();

    static void register(ExternalAttackResolver resolver) {
        if (resolver != null) {
            RESOLVERS.add(resolver);
        }
    }

    @Nullable
    static ResolvedExternalAttack resolveAny(DamageSource source, LivingEntity target) {
        for (ExternalAttackResolver resolver : RESOLVERS) {
            ResolvedExternalAttack hit = resolver.resolve(source, target);
            if (hit != null && hit.element() != null) {
                return hit;
            }
        }
        return null;
    }

    @Nullable
    ResolvedExternalAttack resolve(DamageSource source, LivingEntity target);
}
