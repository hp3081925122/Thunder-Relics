package org.hp.thunderrelics.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.hp.hpslib.render.bossbar.BossBarGaugeTracker;
import org.hp.hpslib.render.bossbar.HpsBossBar;
import org.hp.hpslib.render.bossbar.HpsBossBarCanvas;
import org.hp.thunderrelics.Thunderrelics;
import org.hp.thunderrelics.entity.ThunderKingEntity;

// 仅替换雷霆君王对应的血条，委托 HPSlib 统一分发与残影追踪。
@Mod.EventBusSubscriber(modid = Thunderrelics.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ThunderBossOverlay {
    private static final ResourceLocation FRAME_TEXTURE = new ResourceLocation(Thunderrelics.MOD_ID, "textures/gui/thunder_boss.png");
    private static final ResourceLocation FILL_TEXTURE = new ResourceLocation(Thunderrelics.MOD_ID, "textures/gui/thunder_boss_fill.png");
    private static final int FRAME_WIDTH = 320;
    private static final int FRAME_HEIGHT = 46;
    private static final int FILL_WIDTH = 230;
    private static final int FILL_HEIGHT = 8;
    // 原图尺寸只用于纹理采样，屏幕尺寸独立设置，避免随图集尺寸撑大界面。
    private static final int DISPLAY_WIDTH = 170;
    private static final int DISPLAY_HEIGHT = 25;
    private static final int SLOT_WIDTH = 128;
    private static final int SLOT_HEIGHT = 3;
    // 掉血停留十刻后按指数比例平滑收束，全版本保持一致。
    private static final BossBarGaugeTracker GHOST_TRACKER = BossBarGaugeTracker.exponential(10.0F, 0.88F, 4.0F, 18.0F);

    private ThunderBossOverlay() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        HpsBossBar.registerByMatcher(Thunderrelics.MOD_ID + ":thunder_king", ThunderBossOverlay::matches, ThunderBossOverlay::render, 0);
    }

    // 使用服务端同步的唯一编号匹配血条，支持同场多个首领和命名牌。
    private static boolean matches(LerpingBossEvent boss) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return false;
        }
        for (var entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof ThunderKingEntity king
                    && king.getBossBarId().filter(boss.getId()::equals).isPresent()) {
                return true;
            }
        }
        return false;
    }

    private static boolean render(HpsBossBar.Context ctx) {
        ctx.setIncrement(DISPLAY_HEIGHT + 12);
        HpsBossBarCanvas canvas = ctx.canvas();
        // 使用原版血条中心点定位，避免界面缩放或多个血条时出现水平偏移。
        int centerX = ctx.x() + 91;
        int x = centerX - DISPLAY_WIDTH / 2;
        int y = ctx.y();
        canvas.beginBlend();
        canvas.blitScaled(FRAME_TEXTURE, x, y, DISPLAY_WIDTH, DISPLAY_HEIGHT,
                0.0F, 0.0F, FRAME_WIDTH, FRAME_HEIGHT, FRAME_WIDTH, FRAME_HEIGHT);
        BossBarGaugeTracker.Sample sample = GHOST_TRACKER.sample(
                ctx.bossEvent().getId(), ctx.bossEvent().getProgress(), ctx.renderTimeTicks(), 1);
        int width = Math.round(SLOT_WIDTH * sample.progress());
        int ghostWidth = Math.round(SLOT_WIDTH * sample.ghostProgress());
        // 掉血残影短暂停留后缓慢追上当前血量。
        if (ghostWidth > width) {
            canvas.fill(x + 21 + width, y + 15, x + 21 + ghostWidth, y + 15 + SLOT_HEIGHT, 0xFFE8CF8E);
            canvas.fill(x + 21 + width, y + 15 + SLOT_HEIGHT - 1, x + 21 + ghostWidth, y + 15 + SLOT_HEIGHT, 0xFFB08A4E);
        }
        if (width > 0) {
            int sourceWidth = Math.round((float) width * FILL_WIDTH / SLOT_WIDTH);
            canvas.blitScaled(FILL_TEXTURE, x + 21, y + 15, width, SLOT_HEIGHT,
                    0.0F, 0.0F, sourceWidth, FILL_HEIGHT, FILL_WIDTH, FILL_HEIGHT);
        }
        if (width > 0 || ghostWidth > 0) {
            // 重绘中央王冠窄条，保证尖端遮挡电能与残影。
            canvas.blitScaled(FRAME_TEXTURE, x + 81, y, 8, DISPLAY_HEIGHT,
                    152.0F, 0.0F, 16, FRAME_HEIGHT, FRAME_WIDTH, FRAME_HEIGHT);
        }
        canvas.endBlend();
        canvas.drawCenteredText(ctx.bossEvent().getName(), centerX, y - 9, 0xFFE4D2A4, true);
        return true;
    }
}
