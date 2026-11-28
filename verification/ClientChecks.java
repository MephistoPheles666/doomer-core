package checks;

import hu.samuel.doomercore.*;
import hu.samuel.doomercore.client.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import java.lang.reflect.Field;

public final class ClientChecks implements ClientModInitializer {
    private int stage, ticks, worldTicks, smoked;
    private boolean prepared;
    private static volatile boolean lit;
    private final RealmClientChecks realms = new RealmClientChecks();
    private final BoozeClientChecks booze = new BoozeClientChecks();
    private final ResidentClientChecks residents = new ResidentClientChecks();
    private final GolemClientChecks golems = new GolemClientChecks();
    private final UnderSnowClientChecks snow = new UnderSnowClientChecks();
    private net.minecraft.client.resources.sounds.SoundInstance initialTrack;
    private void check(boolean ok,String message) { if(!ok)throw new AssertionError(message);System.out.println("CLIENT PASS: "+message); }
    public void onInitializeClient() {
        if(Boolean.getBoolean("doomer.visualProbe"))return;
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            try { tick(mc); }
            catch(Throwable e) {e.printStackTrace();System.out.println("DOOMER CLIENT CHECKS FAILED");mc.stop();}
        });
    }
    private void checkDrinkingPose(Minecraft mc,net.minecraft.client.renderer.entity.player.AvatarRenderer<?> renderer,
            net.minecraft.client.renderer.entity.state.AvatarRenderState state) {
        CigaretteState extra=(CigaretteState)state;
        check(extra.doomercore$holdsBeer(mc.player.getMainArm()) && !extra.doomercore$holdsBeer(mc.player.getMainArm().getOpposite()),
                "only the hand with the beer takes the bottle grip");
        check(extra.doomercore$drinkArm()==mc.player.getMainArm() && !extra.doomercore$bottle().isEmpty()
                && extra.doomercore$drinkTicks()>2,"the drinking hand holds its own bottle: "+extra.doomercore$drinkTicks());
        extra.doomercore$drink(extra.doomercore$drinkArm(),16);
        var model=(net.minecraft.client.model.player.PlayerModel)renderer.getModel();
        model.setupAnim(state);
        float armUp=model.rightArm.xRot,headBack=model.head.xRot;
        extra.doomercore$drink(null,0);
        model.setupAnim(state);
        float carried=model.rightArm.xRot;
        extra.doomercore$holdsBeer(false,false);
        model.setupAnim(state);
        float empty=model.rightArm.xRot;
        extra.doomercore$holdsBeer(false,true);
        model.setupAnim(state);
        check(Math.abs(empty-carried-DrinkAnimation.CARRY_RAISE)<.01F,"an arm holding a beer is raised to hold it out in front: "+carried+" "+empty);
        check(armUp<-1 && armUp<model.rightArm.xRot-.7F && headBack<model.head.xRot-.2F,
                "in third person the arm lifts the bottle and the head tips back: "+armUp+" "+headBack);
        check(DrinkAnimation.reach(0)==0 && DrinkAnimation.reach(16)==1 && DrinkAnimation.reach(BeerItem.DRINK_TICKS)==0
                && DrinkAnimation.tip(24)>DrinkAnimation.tip(10) && DrinkAnimation.gulp(11)>.9F && DrinkAnimation.gulp(3)==0,
                "the bottle goes up, tips further with each gulp and comes down again");
    }
    private void checkSnowSpecks(Minecraft mc) {
        var shape=mc.getModelManager().getBlockStateModelSet().get(DoomerCore.SNOW_CAP.defaultBlockState());
        check(shape instanceof SnowCapModel,"the snow cap model replaces its placeholder");
        var cane=((SnowCapModel)shape).specks(Blocks.SUGAR_CANE.defaultBlockState());
        long first=cane.stream().filter(b->Math.abs((b.getCenter().x-.5)-(b.getCenter().z-.5))<.07).count();
        long second=cane.stream().filter(b->Math.abs((b.getCenter().x-.5)+(b.getCenter().z-.5))<.07).count();
        check(cane.size()>=8 && first>=3 && second>=3 && cane.stream().allMatch(b->
                Math.abs((b.getCenter().x-.5)-(b.getCenter().z-.5))<.1 || Math.abs((b.getCenter().x-.5)+(b.getCenter().z-.5))<.1),
                "snow on sugar cane makes an X where its picture is: "+cane.size()+" specks");
        var poppy=((SnowCapModel)shape).specks(Blocks.POPPY.defaultBlockState());
        double top=poppy.stream().mapToDouble(b->b.maxY).max().orElse(0);
        check(!poppy.isEmpty() && poppy.size()<cane.size() && top<.8,"a flower carries less snow, on its own top: "+poppy.size()+" up to "+top);
    }
    /** On the client only: a patch of ground high in the air, with a fence line, a wall and a gate on it. */
    private void checkSnowUnderFences(Minecraft mc) {
        var level=mc.level;
        BlockPos base=mc.player.blockPosition().atY(220);
        var changed=new java.util.LinkedHashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        java.util.function.BiConsumer<BlockPos,net.minecraft.world.level.block.state.BlockState> put=(pos,state)->{
            changed.putIfAbsent(pos,level.getBlockState(pos));
            level.setBlock(pos,state,2|16);
        };
        for(int x=-2;x<=8;x++)for(int z=-2;z<=2;z++) {
            put.accept(base.offset(x,-1,z),Blocks.GRASS_BLOCK.defaultBlockState());
            put.accept(base.offset(x,0,z),Blocks.AIR.defaultBlockState());
            put.accept(base.offset(x,1,z),Blocks.AIR.defaultBlockState());
        }
        BlockPos[] things={base,base.offset(2,0,0),base.offset(4,0,0)};
        var kinds=new net.minecraft.world.level.block.Block[]{Blocks.OAK_FENCE,Blocks.COBBLESTONE_WALL,Blocks.OAK_FENCE_GATE};
        for(int i=0;i<3;i++) {
            put.accept(things[i],kinds[i].defaultBlockState());
            put.accept(things[i].east(),kinds[i].defaultBlockState());
            put.accept(things[i].above(),DoomerCore.SNOW_CAP.defaultBlockState());
            put.accept(things[i].east().above(),DoomerCore.SNOW_CAP.defaultBlockState());
        }
        boolean bare=true,stands=true;
        for(int i=0;i<3;i++) {
            bare&=!hu.samuel.doomercore.UnderSnow.covered(level,things[i]);
            stands&=hu.samuel.doomercore.UnderSnow.standsInSnow(kinds[i].defaultBlockState(),Blocks.GRASS_BLOCK.defaultBlockState());
        }
        put.accept(base.offset(-1,0,0),Blocks.SNOW.defaultBlockState());
        put.accept(base.offset(2,0,1),Blocks.SNOW.defaultBlockState());
        put.accept(base.offset(6,0,0),Blocks.SNOW.defaultBlockState());
        boolean snowed=true;
        for(BlockPos thing:things)snowed&=hu.samuel.doomercore.UnderSnow.covered(level,thing);
        var order=new java.util.ArrayList<>(changed.keySet());
        java.util.Collections.reverse(order);
        for(BlockPos pos:order)level.setBlock(pos,changed.get(pos),2|16);
        check(stands && snowed,"snow lies around fences, walls and gates in a snowfield");
        check(bare,"on cleared ground the snow on their tops does not whiten the ground under them");
    }
    private void checkSpareCigarette(Minecraft mc,net.minecraft.client.renderer.entity.player.AvatarRenderer<?> renderer) {
        var inventory=mc.player.getInventory();
        ItemStack held=inventory.getSelectedItem();
        ItemStack half=new ItemStack(DoomerCore.LIT_CIGARETTE);
        half.setDamageValue(3000);
        inventory.setItem(inventory.getSelectedSlot(),LitCigaretteItem.extinguish(half));
        var state=new net.minecraft.client.renderer.entity.state.AvatarRenderState();
        ((net.minecraft.client.renderer.entity.player.AvatarRenderer)renderer).extractRenderState(mc.player,state,0);
        inventory.setItem(inventory.getSelectedSlot(),held);
        CigaretteState extra=(CigaretteState)state;
        check(!extra.doomercore$handCigarette().isEmpty()
                && Math.abs(extra.doomercore$handCigaretteLength()-CigaretteGrip.lengthShare(.5F))<.001F,
                "a cigarette in the main hand is gripped too, at its burnt length");
        float whole=CigaretteGrip.hand(1,0,1).z,stub=CigaretteGrip.hand(1,0,CigaretteGrip.lengthShare(1)).z;
        check(whole>-2 && -2-(stub-(CigaretteGrip.lengthShare(1)-CigaretteGrip.behind(0,CigaretteGrip.lengthShare(1)))*CigaretteGrip.LENGTH)>=.99F
                && stub<=whole,"the carried cigarette comes out of the fist, and even a stub stays in sight");
    }
    private double length(Minecraft mc,ItemStack stack) {
        var render=new net.minecraft.client.renderer.item.ItemStackRenderState();
        mc.getItemModelResolver().updateForLiving(render,stack,net.minecraft.world.item.ItemDisplayContext.HEAD,mc.player);
        return render.getModelBoundingBox().getYsize();
    }
    private void checkBurnDown(Minecraft mc) {
        double fresh=length(mc,new ItemStack(DoomerCore.CIGARETTE));
        double lit=Double.MAX_VALUE,stub=Double.MAX_VALUE;
        boolean shrinking=true;
        java.util.Set<Double> lengths=new java.util.HashSet<>();
        for(int burnt=0;burnt<=6000;burnt+=300) {
            ItemStack burning=new ItemStack(DoomerCore.LIT_CIGARETTE);
            burning.setDamageValue(Math.min(burnt,5999));
            double now=length(mc,burning);
            shrinking&=now<=lit+1e-6;lit=now;lengths.add(Math.round(now*1000)/1000.0);
            if(burnt>0 && burnt<5900) {
                double out=length(mc,LitCigaretteItem.extinguish(burning));
                shrinking&=out<=stub+1e-6;stub=out;
            }
        }
        check(shrinking && lengths.size()>=18 && lit<fresh*.45 && stub<fresh*.45,
                "lit and put-out cigarettes get shorter as they burn: "+lengths.size()+" lengths, "+fresh+" to "+lit);
    }
    private static void createWorld(Minecraft mc,String name) { createWorld(mc,name,false); }
    private static void createWorld(Minecraft mc,String name,boolean structures) {
        String id=name+"-"+System.currentTimeMillis();
        mc.createWorldOpenFlows().createFreshLevel(id,new net.minecraft.world.level.LevelSettings(id,net.minecraft.world.level.GameType.SURVIVAL,
                        net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT,true,net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
                new net.minecraft.world.level.levelgen.WorldOptions(413,structures,false),
                registries->registries.lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                        .getOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions(),
                mc.gui.screen());
    }
    private static void shot(Minecraft mc,String name) {
        Screenshot.grab(mc.gameDirectory,name+".png",mc.gameRenderer.mainRenderTarget(),1,message->{});
        System.out.println("DOOMER SHOT "+name);
    }
    private void tick(Minecraft mc) throws Exception {
        // Server checks run on the integrated server: no EULA file or network port needed.
        if(Boolean.getBoolean("doomer.serverChecks")) {
            if(stage==0 && mc.gui.screen() instanceof TitleScreen && ++ticks>20) { stage=1;createWorld(mc,"doomer-server",true); }
            else if(stage==1 && ServerChecks.finished) { stage=2;mc.stop(); }
            return;
        }
        if(Boolean.getBoolean("doomer.onlySnow")) {
            if(stage==0 && mc.gui.screen() instanceof TitleScreen && ++ticks>20) { stage=2;ticks=0;createWorld(mc,"doomer-test");return; }
            if(stage==3 && prepared) { stage=10;return; }
        }
        if(stage==0 && mc.gui.screen() instanceof TitleScreen && ++ticks>60) {
            var button=Screens.getWidgets(mc.gui.screen()).stream().filter(w->w.getMessage().getString().equals("Light cigarette")).findFirst();
            check(button.isPresent(),"title screen has a Light cigarette button");
            testControls(mc);
            check(MenuBranding.vanillaOpacity()==1 && !MenuBranding.drewEdition && !MenuBranding.drewQuote,"vanilla title branding is untouched before lighting");
            check(MenuPanorama.shown()==null && !MenuPanorama.drewPanorama && MenuPanorama.darkness()==0,"the vanilla panorama is untouched before lighting");
            shot(mc,"menu-before");
            ((Button)TitleControls.button(mc.gui.screen())).onPress(null);stage=1;ticks=0;
        } else if(stage==1 && ++ticks==103) {
            shot(mc,"menu-first-exhale");
        } else if(stage==1 && ticks==250) {
            check(DoomerClient.menuStrength()>.99F,"menu gradually reaches the full atmosphere");
            check(DoomerMusic.mix>.95F,"menu soundtrack completes its crossfade");
            check(mc.getSoundManager().getAvailableSounds().stream().filter(s->s.getNamespace().equals("doomercore")).count()==70,"all 70 soundtrack events load");
            shot(mc,"menu");
            checkBranding(mc);
            checkPanoramas(mc);
        } else if(stage==1 && ticks==255) {
            var button=TitleControls.button(mc.gui.screen());
            check(button.getMessage().getString().equals("Light another cigarette?") && !button.compact,"the burning menu offers another cigarette");
            long end=DoomerClient.menuEnd,start=DoomerClient.menuStart;
            ((Button)button).onPress(null);
            check(DoomerClient.menuEnd==end+300000 && DoomerClient.menuStart==start && DoomerClient.menuStrength()>.99F,
                    "another menu cigarette adds five minutes without restarting the atmosphere");
            check(System.currentTimeMillis()-DoomerClient.menuIgnite<500,"another menu cigarette replays the lighting animation");
        } else if(stage==1 && ticks==358) {
            shot(mc,"menu-second-exhale");
            testControls(mc);
        } else if(stage==1 && ticks>=380 && ticks<=500 && (ticks-380)%30==0) {
            // Jump to the middle of later slides instead of waiting half a minute for each.
            int slide=(ticks-380)/30;
            if(slide>0) {
                check(MenuPanorama.shown()!=null && !seen.contains(MenuPanorama.shown()) && MenuPanorama.darkness()<.01F,
                        "slide "+slide+" shows another panorama in full view: "+MenuPanorama.shown());
                shot(mc,"menu-panorama-"+slide);
            }
            seen.add(MenuPanorama.shown());
            if(slide<4) {
                long start=System.currentTimeMillis()-(slide+1)*MenuPanorama.SLIDE_MILLIS-12_000;
                DoomerClient.menuStart=start;DoomerClient.menuIgnite=0;
            }
        } else if(stage==1 && ticks==503) {
            DoomerClient.menuStart=System.currentTimeMillis()-3*MenuPanorama.SLIDE_MILLIS;
            check(MenuPanorama.darkness()>.9F,"the swap between panoramas happens behind black");
            DoomerClient.menuStart=System.currentTimeMillis()-12_000;
        } else if(stage==1 && ticks>520) {
            stage=2;ticks=0;createWorld(mc,"doomer-test");
        } else if(stage==2 && mc.player!=null && mc.level!=null) {
            stage=3;ticks=0;
            mc.gui.setScreen(null);
            mc.getSingleplayerServer().execute(()->{
                ServerPlayer player=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                var level=player.level();
                var weather=level.getWeatherData();
                weather.setClearWeatherTime(6000);weather.setRaining(false);weather.setThundering(false);
                level.clockManager().setTotalTicks(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_CLOCK)
                        .getOrThrow(net.minecraft.world.clock.WorldClocks.OVERWORLD),1000);
                for(int x=-16;x<32;x++)for(int z=-16;z<32;z++)level.setBlock(new BlockPos(x,99,z),Blocks.GRASS_BLOCK.defaultBlockState(),3);
                for(int y=100;y<106;y++)level.setBlock(new BlockPos(3,y,0),Blocks.SPRUCE_LOG.defaultBlockState(),3);
                for(int x=0;x<=6;x++)for(int z=-3;z<=3;z++)for(int y=103;y<=106;y++)
                    if(Math.abs(x-3)+Math.abs(z)+(y-103)<8)level.setBlock(new BlockPos(x,y,z),Blocks.SPRUCE_LEAVES.defaultBlockState(),3);
                level.setBlock(new BlockPos(12,100,3),Blocks.CHEST.defaultBlockState(),3);
                player.teleportTo(level,8.5,100,8.5,java.util.Set.of(),180,4,true);
                player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));
                player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(DoomerCore.CIGARETTE));
                player.getAbilities().invulnerable=true;
                prepared=true;
            });
        } else if(stage==3 && prepared) {
            ticks++;
            if(ticks==20)shot(mc,"hint");
            if(ticks==30)mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            if(ticks==40)shot(mc,"carried");
            if(ticks==45)mc.options.setCameraType(CameraType.FIRST_PERSON);
            if(ticks<=50)return;
            check(ClientPlayNetworking.canSend(Packets.Light.TYPE),"lighting channel is negotiated");
            com.mojang.blaze3d.platform.InputConstants.Key key=com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD.getOrCreate(com.mojang.blaze3d.platform.InputConstants.KEY_G);
            DoomerClient.LIGHT.setKey(key);KeyMapping.resetMapping();KeyMapping.click(key);
            stage=4;ticks=0;
        } else if(stage==4) {
            ticks++;
            if(ticks==50) { check(mc.player.getOffhandItem().is(DoomerCore.LIT_CIGARETTE),"the rebound G key lights the cigarette through the server"); shot(mc,"first-person"); }
            if(ticks==54)mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            if(ticks>=58 && ticks<=66) {
                mc.player.setYHeadRot(mc.player.getYRot()-40);
                mc.player.yHeadRotO=mc.player.getYHeadRot();
            }
            if(ticks==64)shot(mc,"inhale");
            if(ticks==96)shot(mc,"smoke-third-person");
            if(ticks==97)mc.options.setCameraType(CameraType.FIRST_PERSON);
            if(ticks==100)shot(mc,"smoke-first-person");
            if(ticks==108)checkSmoke(mc);
            if(ticks==110)check(mc.level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD) && DoomerMusic.mix==0 && RealmClientChecks.track()==null,
                    "the doomer soundtrack never starts before actual dimension entry");
            if(ticks==240) {
                check(mc.level.dimension().equals(MirrorWorld.OVERWORLD),"real client enters the reflection dimension");
                check(DoomerClient.strength>.95F,"client receives the authoritative effect state");
                check(mc.gameRenderer.getAppliedPostEffects().stream().anyMatch(i->i.getNamespace().equals("doomercore")),"the custom post-processing shader renders successfully");
                check(DoomerMusic.mix>0 && DoomerMusic.mix<.8F,"the soundtrack gradually fades in after actual dimension entry");
                Field f=DoomerMusic.class.getDeclaredField("track");f.setAccessible(true);
                var sound=(net.minecraft.client.resources.sounds.SoundInstance)f.get(null);
                initialTrack=sound;
                check(sound!=null && mc.getSoundManager().isActive(sound),"the supplied Vorbis soundtrack is playing");
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                mc.getSingleplayerServer().execute(()->{
                    var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
                    p.getOffhandItem().setDamageValue(36);
                    DoomerCore.sync(p);
                });
            }
            if(ticks==270) {
                check(RealmClientChecks.track()==initialTrack,"the first doomer track starts once without a transition restart");
                shot(mc,"third-person");
                if(Boolean.getBoolean("doomer.visualChecks")) { System.out.println("DOOMER VISUAL CHECKS PASSED");mc.stop();stage=5;return; }
            }
            if(ticks==300)shot(mc,"smoke-doomer");
            if(ticks==274)mc.getSingleplayerServer().execute(()->{
                var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(DoomerCore.BEER));
            });
            if(ticks==282) { mc.options.keyUse.setDown(true); mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND); }
            if(ticks==290) {
                var renderer=(net.minecraft.client.renderer.entity.player.AvatarRenderer)mc.getEntityRenderDispatcher().getRenderer(mc.player);
                var state=new net.minecraft.client.renderer.entity.state.AvatarRenderState();
                renderer.extractRenderState(mc.player,state,0);
                check(state.isUsingItem && state.heldOnHead.isEmpty() && !((CigaretteState)state).doomercore$mouthItem().isEmpty(),
                        "beer drinking and cigarette rendering use independent item states");
                checkDrinkingPose(mc,renderer,state);
                checkBurnDown(mc);
                checkSpareCigarette(mc,renderer);
                checkSnowSpecks(mc);
                checkSnowUnderFences(mc);
            }
            if(ticks==310) {
                mc.options.keyUse.setDown(false);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.getSingleplayerServer().execute(()->{
                    var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    p.stopUsingItem();
                    p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
                    p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
                });
            }
            if(ticks==345) {
                check(mc.level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD),"offhand removal returns the actual client immediately");
                check(DoomerClient.strength>.65F && DoomerMusic.mix>0 && RealmClientChecks.track()==initialTrack,
                        "offhand cancellation keeps music and filter while fading in the normal world");
            }
            if(ticks==570) {
                check(mc.level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD),"real client returns to the original dimension");
                check(DoomerClient.strength<.01F && DoomerMusic.mix<.02F,"image and music return to normal");
                check(!mc.level.isRaining(),"reflection snowfall does not leak into the original world");
                check(mc.player.getMainHandItem().is(Items.DIAMOND_PICKAXE),"player can switch the active item while smoking");
                mc.getSingleplayerServer().execute(()->{
                    var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));
                    p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(DoomerCore.CIGARETTE));
                    DoomerCore.session(p).lastLight=Long.MIN_VALUE;DoomerCore.light(p);
                });
            }
            if(ticks==815) {
                check(mc.level.dimension().equals(MirrorWorld.OVERWORLD),"a fresh cigarette works after cancellation");
                mc.getSingleplayerServer().execute(()->{
                    var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.MILK_BUCKET));
                });
            }
            if(ticks==830) { mc.options.keyUse.setDown(true); mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND); }
            if(ticks==885) {
                mc.options.keyUse.setDown(false);
                check(mc.level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD) && !mc.player.hasEffect(DoomerCore.DOOMER),"actual milk drinking returns the client and removes the status effect");
                check(DoomerClient.strength>.65F && DoomerMusic.mix>0,"milk returns before the image and soundtrack fade away");
                check(mc.player.getOffhandItem().is(DoomerCore.CIGARETTE) && mc.player.getOffhandItem().getDamageValue()>0,
                        "the client sees a put-out, partly smoked cigarette");
            }
            if(ticks==1110) {
                check(DoomerClient.strength<.01F && DoomerMusic.mix<.02F,"milk cancellation completes both fades without reactivation");
                check(!mc.level.isRaining(),"normal weather is preserved after drinking milk");
                smoked=mc.player.getOffhandItem().getDamageValue();
                shot(mc,"put-out");
                mc.getSingleplayerServer().execute(()->{
                    var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));
                });
            }
            if(ticks==1125)KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD.getOrCreate(com.mojang.blaze3d.platform.InputConstants.KEY_G));
            if(ticks==1140) {
                var effect=mc.player.getEffect(DoomerCore.DOOMER);
                check(mc.player.getOffhandItem().is(DoomerCore.LIT_CIGARETTE) && effect!=null
                        && Math.abs(effect.getDuration()-(6000-smoked))<40,"the key relights it with only the unsmoked time");
                check(DoomerClient.burn(mc.player.getId(),0)<30,"the relit cigarette replays the lighting animation");
            }
            if(ticks==1225) { checkSmoke(mc);shot(mc,"smoke-relit"); }
            if(ticks==1300)mc.getSingleplayerServer().execute(()->DoomerCore.cancel(
                    mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())));
            if(ticks==1540) { stage=5;realms.begin(mc); }
        } else if(stage==5 && realms.tick(mc)) {
            stage=7;
        } else if(stage==7 && booze.tick(mc)) {
            stage=8;
        } else if(stage==8 && residents.tick(mc)) {
            stage=9;
        } else if(stage==9 && golems.tick(mc)) {
            stage=10;
        } else if(stage==10 && snow.tick(mc)) {
            System.out.println("DOOMER CLIENT CHECKS PASSED");stage=6;mc.stop();
        }
    }
    private final java.util.Set<net.minecraft.resources.Identifier> seen = new java.util.HashSet<>();
    private void checkPanoramas(Minecraft mc) throws Exception {
        check(MenuPanorama.drewPanorama && MenuPanorama.shown()!=null && MenuPanorama.darkness()<.01F,"the title turns through a doomer panorama");
        var hashes=new java.util.HashSet<Integer>();
        for(int number=1;number<=MenuPanorama.COUNT;number++) {
            // The vanilla loader rejects faces that are missing, not square or of different sizes.
            try(var contents=new net.minecraft.client.renderer.texture.CubeMapTexture(MenuPanorama.id(number)).loadContents(mc.getResourceManager())) {
                var image=contents.image();
                if(image.getWidth()!=1024 || image.getHeight()!=6144)throw new AssertionError("panorama "+number+" is "+image.getWidth()+"x"+image.getHeight());
                var sample=new int[256];
                for(int i=0;i<256;i++)sample[i]=image.getPixel((i*397)%1024,(i*1213)%6144);
                hashes.add(java.util.Arrays.hashCode(sample));
            }
        }
        check(hashes.size()==MenuPanorama.COUNT,"twenty different 1024 pixel panoramas load as cube maps");
    }
    private void checkBranding(Minecraft mc) throws Exception {
        check(MenuBranding.drewEdition,"the title shows the Doomer Edition lettering");
        check(MenuBranding.drewQuote,"the splash is replaced by a quote");
        long vanilla;
        try(var reader=mc.getResourceManager().openAsReader(net.minecraft.resources.Identifier.withDefaultNamespace("texts/splashes.txt"))) {
            vanilla=reader.lines().filter(line->!line.isBlank()).count();
        }
        var quotes=MenuBranding.quotes();
        check(quotes.size()==vanilla,"there are as many quotes as vanilla splashes: "+quotes.size());
        check(quotes.stream().map(q->q.text()).distinct().count()==quotes.size(),"no quote repeats");
        check(quotes.stream().allMatch(q->mc.font.split(net.minecraft.network.chat.Component.literal(q.text()),220).size()<=2),"every quote fits on two lines");
    }
    private void testControls(Minecraft mc) {
        var screen=mc.gui.screen();int oldWidth=screen.width,oldHeight=screen.height;
        for(int[] size:new int[][]{{427,240},{533,300},{320,240},{480,330}}) {
            screen.resize(size[0],size[1]);TitleControls.layout(screen);
            var own=TitleControls.button(screen);
            boolean clear=own!=null && own.visible && own.getX()>=0 && own.getY()>=0 && own.getX()+own.getWidth()<=screen.width && own.getY()+own.getHeight()<=screen.height-16;
            for(var other:Screens.getWidgets(screen)) if(other!=own && other.visible && TitleControls.intersects(own.getX(),own.getY(),own.getWidth(),own.getHeight(),other))clear=false;
            check(clear,"responsive title button has no overlap at "+size[0]+" x "+size[1]);
        }
        screen.resize(oldWidth,oldHeight);TitleControls.layout(screen);
        check(DoomerClient.LIGHT.getCategory().label().getString().equals("Doomer-core"),"the rebindable action has a translated category");
        check(java.util.Arrays.asList(mc.options.keyMappings).contains(DoomerClient.LIGHT),"the lighting action appears in vanilla Key Binds");
        var input=com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(4);
        DoomerClient.LIGHT.setKey(input);KeyMapping.resetMapping();KeyMapping.click(input);
        check(DoomerClient.LIGHT.consumeClick(),"mouse buttons can be assigned to the lighting action");
        DoomerClient.LIGHT.setKey(DoomerClient.LIGHT.getDefaultKey());KeyMapping.resetMapping();
        check(new ModMenuEntry().getModConfigScreenFactory().create(screen) instanceof net.minecraft.client.gui.screens.options.controls.KeyBindsScreen,"Mod Menu opens the key binding settings");
    }
    private void checkSmoke(Minecraft mc) throws Exception {
        Field groups=net.minecraft.client.particle.ParticleEngine.class.getDeclaredField("particles");groups.setAccessible(true);
        Field particles=net.minecraft.client.particle.ParticleGroup.class.getDeclaredField("particles");particles.setAccessible(true);
        Field alpha=net.minecraft.client.particle.SingleQuadParticle.class.getDeclaredField("alpha");alpha.setAccessible(true);
        int count=0;boolean translucent=true;
        for(Object group:((java.util.Map<?,?>)groups.get(mc.particleEngine)).values())
            for(Object particle:(java.util.Queue<?>)particles.get(group)) if(particle instanceof CigaretteSmokeParticle smoke) {
                count++;float opacity=alpha.getFloat(smoke);
                // Opaque enough to survive the shader cutoff, still see-through and small.
                translucent &= opacity>.2F && opacity<.66F && smoke.getQuadSize(0)<.23F;
            }
        check(count>=10 && count<=60 && translucent,"actual exhaled smoke is a visible translucent cloud: "+count);
    }
}
