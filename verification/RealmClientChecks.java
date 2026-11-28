package checks;

import hu.samuel.doomercore.*;
import hu.samuel.doomercore.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.Consumer;

public final class RealmClientChecks {
    private int stage,ticks,total;
    private UUID playerId;
    private SoundInstance originalTrack;
    private volatile Throwable failure;
    private volatile boolean litPortal,litEndPortal;
    private volatile Vec3 returnPosition;
    private boolean netherView,endView;

    private void check(boolean condition,String label) {
        if(!condition)throw new AssertionError(label);
        System.out.println("CLIENT PASS: "+label);
    }
    public static SoundInstance track() throws Exception {
        var f=DoomerMusic.class.getDeclaredField("track");f.setAccessible(true);return (SoundInstance)f.get(null);
    }
    private void server(Minecraft mc,Consumer<ServerPlayer> operation) {
        mc.getSingleplayerServer().execute(()->{
            try {operation.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(playerId));}
            catch(Throwable error) {failure=error;}
        });
    }
    public void begin(Minecraft mc) {
        playerId=mc.player.getUUID();
        server(mc,p->{
            // Keep the test lava contained while the ordinary Nether continues ticking.
            var nether=p.level().getServer().getLevel(Level.NETHER);
            ServerChecks.room(nether,99,107);
            BlockPos lava=new BlockPos(7,100,7);
            for(var direction:net.minecraft.core.Direction.Plane.HORIZONTAL)
                nether.setBlock(lava.relative(direction),Blocks.NETHERRACK.defaultBlockState(),3);
            nether.setBlock(lava,Blocks.LAVA.defaultBlockState(),3);
            BlockPos gate=new BlockPos(0,99,1);ServerChecks.frame(nether,gate);
            net.minecraft.world.level.portal.PortalShape.findEmptyPortalShape(nether,gate.offset(1,1,0),net.minecraft.core.Direction.Axis.X)
                    .orElseThrow().createPortalBlocks(nether);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));
            p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(DoomerCore.CIGARETTE));
            DoomerCore.session(p).lastLight=Long.MIN_VALUE;DoomerCore.light(p);
        });
    }
    private boolean ready(Minecraft mc,ResourceKey<Level> dimension) {
        return mc.level!=null && mc.player!=null && mc.level.dimension().equals(dimension)
                && mc.getConnection()!=null && mc.getConnection().hasClientLoaded();
    }
    private void next(int value) {stage=value;ticks=0;}
    private void enter(ServerPlayer p,BlockPos position,Portal portal) {
        p.teleportTo(p.level(),position.getX()+.5,position.getY(),position.getZ()+.5,Set.of(),180,0,true);
        p.setPortalCooldown(0);p.portalProcess=null;p.setAsInsidePortal(portal,position);
    }
    private void musicSurvives(Minecraft mc,String label) throws Exception {
        check(track()==originalTrack && mc.getSoundManager().isActive(originalTrack) && DoomerMusic.mix>.95F,label);
    }
    private void storm(Minecraft mc,String label) {
        WeatherRenderState state=new WeatherRenderState();
        try(WeatherEffectRenderer renderer=new WeatherEffectRenderer()) {
            renderer.extractRenderState(mc.level,0,mc.player.getEyePosition(),state);
        }
        check(state.intensity==1 && state.snowColumns.size()>20 && state.rainColumns.isEmpty(),label);
    }
    public boolean tick(Minecraft mc) throws Exception {
        if(failure!=null)throw new AssertionError("Realm setup failed",failure);
        if(++total>4000)throw new AssertionError("Realm client timeout at stage "+stage);
        ticks++;
        switch(stage) {
            case 0 -> {
                if(!ready(mc,MirrorWorld.OVERWORLD) || DoomerMusic.mix<.99F)return false;
                originalTrack=track();
                check(originalTrack!=null && mc.getSoundManager().isActive(originalTrack),"the in-world ten second music entry fade reaches full volume");
                server(mc,p->{
                    BlockPos frame=new BlockPos(8,99,12);ServerChecks.frame(p.level(),frame);ServerChecks.ignite(p,frame);
                    litPortal=p.level().getBlockState(frame.offset(1,1,0)).is(Blocks.NETHER_PORTAL);
                    enter(p,frame.offset(1,1,0),(Portal)Blocks.NETHER_PORTAL);
                });next(1);
            }
            case 1 -> {
                if(!ready(mc,MirrorWorld.NETHER))return false;
                if(!netherView) {
                    netherView=true;ticks=0;
                    server(mc,p->p.teleportTo(p.level(),8.5,100,8.5,Set.of(),180,12,true));
                    return false;
                }
                if(ticks<50)return false;
                check(litPortal,"the client crosses a portal lit with actual flint and steel");
                musicSurvives(mc,"Nether portal travel preserves the same playing doomer track");
                check(mc.level.dimensionType().coordinateScale()==8 && !mc.level.canSeeSky(mc.player.blockPosition()),"the player reaches the real cold Nether beneath its ceiling");
                check(mc.level.getBlockState(new BlockPos(7,100,7)).is(Blocks.PACKED_ICE),"the client sees ice instead of Nether lava");
                check(mc.level.getBlockState(new BlockPos(4,100,4)).is(Blocks.SNOW),"the client sees real snow on the cavern floor");
                storm(mc,"heavy snow renders inside the Nether beneath bedrock and a cave roof");
                net.minecraft.client.Screenshot.grab(mc.gameDirectory,"nether.png",mc.gameRenderer.mainRenderTarget(),1,message->{});next(2);
            }
            case 2 -> {
                if(ticks<30)return false;
                server(mc,p->enter(p,new BlockPos(1,100,1),(Portal)Blocks.NETHER_PORTAL));next(3);
            }
            case 3 -> {
                if(!ready(mc,MirrorWorld.OVERWORLD) || ticks<40)return false;
                musicSurvives(mc,"the return Nether portal keeps the active doomer track");
                server(mc,p->{
                    BlockPos center=new BlockPos(12,100,8);ServerChecks.endFrame(p,center);
                    litEndPortal=p.level().getBlockState(center).is(Blocks.END_PORTAL);
                    enter(p,center,(Portal)Blocks.END_PORTAL);
                });next(4);
            }
            case 4 -> {
                if(!ready(mc,MirrorWorld.END))return false;
                if(!endView) {
                    endView=true;ticks=0;
                    server(mc,p->{
                        p.level().setBlock(new BlockPos(40,74,40),Blocks.OBSIDIAN.defaultBlockState(),3);
                        p.teleportTo(p.level(),40.5,75,40.5,Set.of(),135,45,true);
                    });
                    return false;
                }
                if(ticks<50)return false;
                // The biome is only known once the arrival chunk has reached the client.
                if(ticks<400 && mc.level.getChunkSource().getChunkNow(mc.player.chunkPosition().x(),mc.player.chunkPosition().z())==null)return false;
                check(litEndPortal,"the final Eye of Ender activates a usable End portal");
                musicSurvives(mc,"End portal travel preserves the same playing doomer track");
                check(mc.level.getBiome(mc.player.blockPosition()).value().getBaseTemperature()<0,"the client reaches a genuinely frozen End biome");
                storm(mc,"the cold End renders a continuous heavy snowstorm");
                net.minecraft.client.Screenshot.grab(mc.gameDirectory,"end.png",mc.gameRenderer.mainRenderTarget(),1,message->{});next(5);
            }
            case 5 -> {
                if(ticks<30)return false;
                server(mc,p->{
                    BlockPos exit=p.blockPosition();p.level().setBlock(exit,Blocks.END_PORTAL.defaultBlockState(),3);
                    enter(p,exit,(Portal)Blocks.END_PORTAL);
                });next(6);
            }
            case 6 -> {
                if(!ready(mc,MirrorWorld.OVERWORLD) || ticks<30)return false;
                musicSurvives(mc,"the End exit returns to the cold respawn realm without restarting music");
                server(mc,p->p.teleport(((EndPortalBlock)Blocks.END_PORTAL).getPortalDestination(p.level(),p,p.blockPosition())));next(7);
            }
            case 7 -> {
                if(!ready(mc,MirrorWorld.END) || ticks<30)return false;
                server(mc,p->{ returnPosition=p.position();DoomerCore.session(p).remaining=1; });next(8);
            }
            case 8 -> {
                if(!ready(mc,Level.END))return false;
                check(returnPosition!=null && mc.player.position().distanceTo(returnPosition)<.3,"natural expiry returns to the normal End at the current position");
                musicSurvives(mc,"the track is still playing after arrival back in the normal End");
                check(DoomerClient.strength>.9F,"the full filter remains until arrival back in the normal realm");
                next(9);
            }
            case 9 -> {
                if(ticks==50)check(DoomerClient.strength>.65F && DoomerClient.strength<.85F && DoomerMusic.mix>.65F,
                        "image and music retain three quarters of their strength after returning for 2.5 seconds");
                if(ticks==100)check(DoomerClient.strength>.4F && DoomerClient.strength<.6F && DoomerMusic.mix>.4F && DoomerMusic.mix<.6F,
                        "image and music both reach their halfway point five seconds after return");
                if(ticks==110)server(mc,p->{
                    p.seenCredits=true;
                    BlockPos exit=p.blockPosition();p.level().setBlock(exit,Blocks.END_PORTAL.defaultBlockState(),3);
                    enter(p,exit,(Portal)Blocks.END_PORTAL);
                });
                if(ticks==180)check(DoomerClient.strength>0 && DoomerMusic.mix>0 && track()==originalTrack,
                        "the return fade continues smoothly through its final second");
                if(ticks>=215) {
                    check(mc.level.dimension().equals(Level.OVERWORLD),"normal portal travel also works during the return fade");
                    check(DoomerClient.strength==0 && DoomerMusic.mix==0 && track()==null,
                            "the image and soundtrack fade out completely after ten seconds in reality");
                    return true;
                }
            }
        }
        return false;
    }
}
