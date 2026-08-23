# CustomElement 完整战斗链 API 示例

```java
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageType;
import org.tp.tcdex.api.TcdexElementAPI;
import org.tp.tcdex.element.CustomElement;
import org.tp.tcdex.element.ElementCategory;

public class MyModElements {

    public static void register() {
        // 1. 创建并注册全新动态元素身份
        var ember = TcdexElementAPI.registerNewElement("mymod:ember", ElementCategory.LIGHT);

        // 2. 构建完整战斗链
        CustomElement custom = CustomElement.builder(ember, ember.getId(), ElementCategory.LIGHT)
                .displayName("余烬")
                .color(0xFFFF5A00)
                .particle(net.minecraft.core.particles.ParticleTypes.FLAME)
                .stacksPerHit(10f)
                .stateDuration(80)
                .doTPerStack(0.015f)
                .auraPerHit(1.0f)
                .chargeable(true)
                .shieldWeight(1)
                .counter(org.tp.tcdex.element.Elements.ARC)
                .addKeyword("ignite")
                .behavior(new ElementBehavior() {}) // 覆写所需 default 方法
                .processor(new ElementEffectProcessor() {}) // 覆写所需 default 方法
                .keywordHandler(context -> context.getAmount())
                .breakEffect(new ElementBreakEffect() {}) // 覆写所需 default 方法
                .burstEffect((level, player, targets, element) -> {})
                .damageType(ResourceKey.create(Registries.DAMAGE_TYPE,
                        new ResourceLocation("tcdex", "ember"))) // 可选：正式 datapack 伤害类型
                .build();

        // 3. 一次注册完整战斗链
        TcdexElementAPI.registerCustomElement(custom);
    }
}
```
