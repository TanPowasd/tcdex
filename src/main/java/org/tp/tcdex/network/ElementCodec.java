package org.tp.tcdex.network;

import net.minecraft.network.FriendlyByteBuf;
import org.tp.tcdex.element.ElementManager;
import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;

/**
 * 元素网络编码工具：使用字符串 id 替代 ordinal，为动态元素做准备。
 */
public final class ElementCodec {

    private ElementCodec() {
    }

    public static void writeElement(FriendlyByteBuf buf, @Nullable Element element) {
        buf.writeUtf(element == null ? "" : element.getId());
    }

    @Nullable
    public static Element readElement(FriendlyByteBuf buf) {
        String id = buf.readUtf();
        return id.isEmpty() ? null : ElementManager.parseElement(id);
    }
}
