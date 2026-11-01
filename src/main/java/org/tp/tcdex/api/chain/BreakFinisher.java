package org.tp.tcdex.api.chain;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.element.Element;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 破绽类型化命定终结技执行器接口。
 */
@FunctionalInterface
public interface BreakFinisher {

    void execute(ServerLevel level, Player player, LivingEntity target, List<Element> chainElements);

    @Nullable
    default String displayName() {
        return null;
    }
}
