package org.tp.tcdex.reaction;

import org.tp.tcdex.element.Element;

/**
 * 反应词条 ID 生成工具。
 */
public final class ReactionModifierIds {

    private ReactionModifierIds() {
    }

    /** 根据反应定义生成唯一词条 ID，例如 solar_stasis、moon_void_sinkstar（多催化剂全拼） */
    public static String forReaction(ElementReaction reaction) {
        if (reaction == null || reaction.getAuraElement() == null || reaction.getTriggerElement() == null) {
            return "";
        }
        StringBuilder id = new StringBuilder();
        id.append(reaction.getAuraElement().getId());
        id.append('_').append(reaction.getTriggerElement().getId());
        // 全部催化剂按注册序拼接：旧实现只取第一个催化剂，
        // 多催化剂反应的词条 id 会碰撞（审计 #38）。
        for (Element catalyst : reaction.getCatalystElements()) {
            id.append('_').append(catalyst.getId());
        }
        return id.toString();
    }
}
