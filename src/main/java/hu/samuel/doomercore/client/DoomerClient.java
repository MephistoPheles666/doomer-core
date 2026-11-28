package hu.samuel.doomercore.client;

import com.mojang.blaze3d.platform.InputConstants;
import hu.samuel.doomercore.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import java.util.concurrent.ConcurrentHashMap;

public final class DoomerClient implements ClientModInitializer {
    public static final ConcurrentHashMap<Integer, State> STATES = new ConcurrentHashMap<>();
    public static volatile float strength;
    public static volatile boolean musicOverride;
    public static KeyMapping LIGHT;
    public static long menuEnd;
    public static long menuStart;
    public static long menuIgnite;
    private static boolean hadLevel;
    private static boolean returning, returnHandled, returnStarted;
    private static ResourceKey<Level> returnRealm;
    private static float returnFrom, returnMusicFrom, musicAmount;
    private static int returnTicks;

    public static final class State {
        public int remaining, age, fadeOut, burn;
        public boolean smoking, inside;
        public float fadeFrom;
        State(Packets.State p) { remaining = p.remaining(); age = p.age(); fadeOut = p.fadeOut(); fadeFrom=p.fadeFrom();
            inside=p.inside();burn = p.burn(); smoking = p.smoking(); }
        void tick() {
            if (remaining > 0) { remaining--; age++; }
            else if (fadeOut > 0) fadeOut++;
            if (smoking) burn++;
        }
        public float strength() {
            return fadeOut > 0 ? fadeFrom*Math.max(0, 1 - (fadeOut-1) / 200F)
                    : remaining > 0 || inside ? Math.min(1, age / 200F) : 0;
        }
    }

    @Override public void onInitializeClient() {
        PlantSnow.register();
        net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry.getInstance()
                .register(DoomerCore.CIGARETTE_SMOKE, CigaretteSmokeParticle.Provider::new);
        LIGHT = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.doomercore.light", InputConstants.KEY_X,
                KeyMapping.Category.register(DoomerCore.id("doomercore"))));
        ClientPlayNetworking.registerGlobalReceiver(Packets.State.TYPE, (p, ctx) -> ctx.client().execute(() -> receive(ctx.client(),p)));
        ClientPlayNetworking.registerGlobalReceiver(Packets.Redraw.TYPE, (p, ctx) -> ctx.client().execute(() -> SnowAim.redraw(ctx.client(), p.pos())));
        ClientPlayNetworking.registerGlobalReceiver(Packets.Booze.TYPE, (p, ctx) -> ctx.client().execute(() -> Tipsiness.receive(ctx.client(), p)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { reset(client); SnowAim.forget(); });
        ClientTickEvents.END_CLIENT_TICK.register(DoomerClient::tick);
        HudElementRegistry.addLast(DoomerCore.id("hint"), (graphics, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.gui.screen() == null && !Tipsiness.downed() && (mc.player.getOffhandItem().is(DoomerCore.CIGARETTE)
                    || (mc.player.getOffhandItem().is(DoomerCore.LIT_CIGARETTE) && mc.player.getInventory().countItem(DoomerCore.CIGARETTE) > 0))
                    && mc.player.getMainHandItem().is(Items.FLINT_AND_STEEL)) {
                String hint = mc.player.getOffhandItem().is(DoomerCore.LIT_CIGARETTE) ? "hint.doomercore.relight" : "hint.doomercore.light";
                graphics.centeredText(mc.font, Component.translatable(hint, LIGHT.getTranslatedKeyMessage()),
                        graphics.guiWidth()/2, Math.max(20, graphics.guiHeight()-96), 0xffd6d2c7);
            }
        });
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (screen instanceof TitleScreen) {
                TitleControls.install(screen);
            }
        });
    }

    public static void lightMenu() {
        long now = System.currentTimeMillis();
        if (now - menuIgnite < 3000) return;
        if (menuEnd <= now) { menuStart = now; MenuPanorama.shuffle(); }
        // Every cigarette replays the lighting animation; the atmosphere keeps its own start.
        menuIgnite = now;
        MenuBranding.newQuote();
        menuEnd = Math.max(menuEnd, now) + 300000;
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.FLINTANDSTEEL_USE, .75F));
    }

    private static void tick(Minecraft mc) {
        if (mc.level != null && !hadLevel) { menuEnd = menuStart = menuIgnite = 0; MenuPanorama.release(); DoomerMusic.reset(mc); }
        hadLevel = mc.level != null;
        if (!mc.isPaused()) {
            STATES.values().forEach(State::tick);
            ExhaleSmoke.tick(mc);
            Tipsiness.tick(mc);
        }
        while (LIGHT.consumeClick()) if (mc.player != null && mc.gui.screen() == null && ClientPlayNetworking.canSend(Packets.Light.TYPE))
            ClientPlayNetworking.send(new Packets.Light());
        if (mc.player != null) {
            State s = STATES.get(mc.player.getId());
            boolean loaded = mc.getConnection() != null && mc.getConnection().hasClientLoaded();
            if (returning) {
                if (loaded && mc.level.dimension().equals(returnRealm)) returnStarted=true;
                float progress = returnTicks / (float)Session.TRANSITION;
                strength = returnFrom * (1-progress);
                musicAmount = returnMusicFrom * (1-progress);
                if (returnStarted && !mc.isPaused() && ++returnTicks > Session.TRANSITION) {
                    returning=false;strength=0;musicAmount=0;
                }
            } else {
                strength = s == null ? 0 : s.strength();
                if (s != null && s.inside && MirrorWorld.isShadow(mc.level) && loaded && !mc.isPaused())
                    musicAmount = Math.min(1,musicAmount+1F/Session.TRANSITION);
                else if (s == null || (s.remaining==0 && !s.inside)) musicAmount=0;
            }
            if (Tipsiness.passedOut()) { strength = 0; returnFrom = 0; }
        } else {
            strength = menuStrength();
            musicAmount=Math.max(0,(strength-.2F)/.8F);
        }
        musicOverride = musicAmount > .001F || returning;
        DoomerMusic.tick(mc, musicAmount);
    }

    private static void receive(Minecraft mc, Packets.State p) {
        STATES.put(p.entityId(),new State(p));
        if (mc.player == null || mc.player.getId()!=p.entityId()) return;
        if (p.remaining()>0) { returning=false;returnHandled=false; }
        else if (p.fadeOut()>0 && !p.inside() && !returnHandled) {
            returnHandled=true;
            returning=true;returnStarted=false;returnRealm=p.realm();returnTicks=0;
            returnFrom=Math.max(strength,p.fadeFrom());returnMusicFrom=musicAmount;
        }
    }

    public static boolean keepMusicDuringTravel() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        State state = STATES.get(mc.player.getId());
        return returning || musicAmount>0 || (state!=null && (state.remaining>0 || state.inside));
    }

    public static float menuStrength() {
        long now = System.currentTimeMillis();
        if (menuEnd == 0) return 0;
        return Math.max(0, Math.min(Math.min(1, (now - menuStart) / 10000F), 1 - (now - menuEnd) / 10000F));
    }
    public static void reset(Minecraft mc) {
        STATES.clear(); Tipsiness.reset(); strength = 0; musicOverride = false; hadLevel = false;
        returning=false;returnHandled=false;returnStarted=false;returnRealm=null;returnTicks=0;musicAmount=0;
        DoomerMusic.reset(mc);
    }
    public static float burn(int id, float partial) {
        Minecraft client = Minecraft.getInstance();
        if (client.level != null && client.level.getEntity(id) instanceof net.minecraft.world.entity.LivingEntity entity
                && !entity.getOffhandItem().is(DoomerCore.LIT_CIGARETTE)) return -1;
        State s = STATES.get(id);
        return s == null || !s.smoking ? -1 : s.burn + partial;
    }
}
