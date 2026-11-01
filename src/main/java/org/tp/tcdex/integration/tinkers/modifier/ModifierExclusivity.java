package org.tp.tcdex.integration.tinkers.modifier;

import net.minecraft.network.chat.Component;
import org.tp.tcdex.core.TcdexConstants;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;
import slimeknights.tconstruct.library.utils.Util;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 匠魂词条双向互斥校验注册表（线程安全，对附属 Mod 开放）。
 */
public final class ModifierExclusivity {

    private static final Map<ModifierId, Set<ModifierId>> EXCLUSIVE = new ConcurrentHashMap<>();

    private ModifierExclusivity() {
    }

    public static void registerAll() {
        registerExclusive(id("elemental"), id("prism_resonance"));
        registerExclusive(id("kinetic_tremors"), id("elemental"));
        registerExclusive(id("kinetic_tremors"), id("prism_resonance"));
        registerExclusive(id("kinetic_siphon"), id("elemental"));
        registerExclusive(id("kinetic_siphon"), id("prism_resonance"));
        registerExclusive(id("five_forces"), id("elemental"));
        registerExclusive(id("five_forces"), id("prism_resonance"));
    }

    public static void registerExclusive(ModifierId a, ModifierId b) {
        if (a == null || b == null || a.equals(b)) {
            return;
        }
        EXCLUSIVE.computeIfAbsent(a, k -> ConcurrentHashMap.newKeySet()).add(b);
        EXCLUSIVE.computeIfAbsent(b, k -> ConcurrentHashMap.newKeySet()).add(a);
    }

    public static void registerExclusiveGroup(ModifierId... ids) {
        if (ids == null || ids.length < 2) {
            return;
        }
        for (int i = 0; i < ids.length; i++) {
            for (int j = i + 1; j < ids.length; j++) {
                registerExclusive(ids[i], ids[j]);
            }
        }
    }

    public static Set<ModifierId> getExclusiveWith(ModifierId self) {
        Set<ModifierId> set = EXCLUSIVE.get(self);
        return set == null ? Collections.emptySet() : Collections.unmodifiableSet(set);
    }

    public static boolean hasConflict(ModifierId self, IToolStackView tool) {
        return findConflict(self, tool) != null;
    }

    @Nullable
    public static ModifierId findConflict(ModifierId self, IToolStackView tool) {
        Set<ModifierId> exclusive = EXCLUSIVE.get(self);
        if (exclusive == null || exclusive.isEmpty() || tool == null) {
            return null;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            if (exclusive.contains(entry.getId())) {
                return entry.getId();
            }
        }
        return null;
    }

    @Nullable
    public static Component validate(IToolStackView tool, ModifierEntry modifier) {
        ModifierId conflict = findConflict(modifier.getId(), tool);
        if (conflict == null) {
            return null;
        }
        Component name = Component.translatable(Util.makeTranslationKey("modifier", conflict));
        return Component.translatable("modifier.tcdex.exclusive", name);
    }

    public static ModifierId id(String path) {
        return new ModifierId(TcdexConstants.id(path));
    }
}
