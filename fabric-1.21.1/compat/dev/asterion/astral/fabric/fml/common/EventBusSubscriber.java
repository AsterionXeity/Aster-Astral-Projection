package dev.asterion.astral.fabric.fml.common;

import dev.asterion.astral.fabric.api.distmarker.Dist;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Only a mark: on Fabric the class has to be handed to the bus by hand. */
@Retention(RetentionPolicy.RUNTIME)
public @interface EventBusSubscriber {
    String modid() default "";

    Dist[] value() default {};
}
