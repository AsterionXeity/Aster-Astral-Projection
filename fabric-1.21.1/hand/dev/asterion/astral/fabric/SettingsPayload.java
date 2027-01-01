package dev.asterion.astral.fabric;

import dev.asterion.astral.AstralProjection;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The server's settings, told to those who join: a client asks some of them too. */
public record SettingsPayload(Map<String, String> all) implements CustomPacketPayload {
    public static final Type<SettingsPayload> TYPE = new Type<>(AstralProjection.id("settings"));
    public static final StreamCodec<FriendlyByteBuf, SettingsPayload> CODEC = ByteBufCodecs.<FriendlyByteBuf, String, String, Map<String, String>>map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.STRING_UTF8)
            .map(SettingsPayload::new, SettingsPayload::all);

    @Override
    public Type<SettingsPayload> type() {
        return TYPE;
    }
}
