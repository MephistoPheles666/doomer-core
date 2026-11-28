package hu.samuel.doomercore;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class Packets {
    public record Light() implements CustomPacketPayload {
        public static final Type<Light> TYPE = new Type<>(DoomerCore.id("light"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Light> CODEC = new StreamCodec<>() {
            public Light decode(RegistryFriendlyByteBuf b) { return new Light(); }
            public void encode(RegistryFriendlyByteBuf b, Light p) {}
        };
        public Type<Light> type() { return TYPE; }
    }

    /** Client to server: whether the digging that follows at {@code pos} is aimed at the snow there. */
    public record AimSnow(boolean snow, net.minecraft.core.BlockPos pos) implements CustomPacketPayload {
        public static final Type<AimSnow> TYPE = new Type<>(DoomerCore.id("aim_snow"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AimSnow> CODEC = new StreamCodec<>() {
            public AimSnow decode(RegistryFriendlyByteBuf b) { return new AimSnow(b.readBoolean(), b.readBlockPos()); }
            public void encode(RegistryFriendlyByteBuf b, AimSnow p) { b.writeBoolean(p.snow); b.writeBlockPos(p.pos); }
        };
        public Type<AimSnow> type() { return TYPE; }
    }

    /** Server to client: the snow of this cell was dug or has come back, so it must be drawn again. */
    public record Redraw(net.minecraft.core.BlockPos pos) implements CustomPacketPayload {
        public static final Type<Redraw> TYPE = new Type<>(DoomerCore.id("redraw"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Redraw> CODEC = new StreamCodec<>() {
            public Redraw decode(RegistryFriendlyByteBuf b) { return new Redraw(b.readBlockPos()); }
            public void encode(RegistryFriendlyByteBuf b, Redraw p) { b.writeBlockPos(p.pos); }
        };
        public Type<Redraw> type() { return TYPE; }
    }

    public record Booze(int entityId, int alcohol, int blackout, int hangover) implements CustomPacketPayload {
        public static final Type<Booze> TYPE = new Type<>(DoomerCore.id("booze"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Booze> CODEC = new StreamCodec<>() {
            public Booze decode(RegistryFriendlyByteBuf b) {
                return new Booze(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt());
            }
            public void encode(RegistryFriendlyByteBuf b, Booze p) {
                b.writeVarInt(p.entityId); b.writeVarInt(p.alcohol); b.writeVarInt(p.blackout); b.writeVarInt(p.hangover);
            }
        };
        public Type<Booze> type() { return TYPE; }
    }

    public record State(int entityId, int remaining, int age, int fadeOut, float fadeFrom, boolean inside,
            ResourceKey<Level> realm, boolean smoking, int burn) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(DoomerCore.id("state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = new StreamCodec<>() {
            public State decode(RegistryFriendlyByteBuf b) {
                return new State(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readFloat(),
                        b.readBoolean(), b.readResourceKey(Registries.DIMENSION), b.readBoolean(), b.readVarInt());
            }
            public void encode(RegistryFriendlyByteBuf b, State p) {
                b.writeVarInt(p.entityId); b.writeVarInt(p.remaining); b.writeVarInt(p.age);
                b.writeVarInt(p.fadeOut); b.writeFloat(p.fadeFrom); b.writeBoolean(p.inside);
                b.writeResourceKey(p.realm); b.writeBoolean(p.smoking); b.writeVarInt(p.burn);
            }
        };
        public Type<State> type() { return TYPE; }
    }
}
