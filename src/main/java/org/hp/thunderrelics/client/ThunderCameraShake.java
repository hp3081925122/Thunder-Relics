package org.hp.thunderrelics.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import org.hp.hpslib.camera.HpsCameraShake;
import org.hp.thunderrelics.entity.RoyalStormWave;
import org.hp.thunderrelics.entity.ThunderFx;

// 监听落雷、砸地与遗石雷殛的冲击时刻，委托 HPSlib 全局镜头震动引擎按距离叠加短时晃动。
public final class ThunderCameraShake {
    private static final Map<Integer, Double> LAST_AGES = new HashMap<>();
    // 原本地实现的满额偏移约 1.1°，映射到 HPSlib（默认 2.4°）按平方根比例缩放约 0.70 倍以还原轻快手感。
    private static final float TRAUMA_SCALE = 0.70F;

    private ThunderCameraShake() {
    }

    // 客户端刻检测各特效第一次跨过冲击刻。
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            LAST_AGES.clear();
            return;
        }
        if (minecraft.isPaused()) return;
        Set<Integer> active = new HashSet<>();
        AABB area = minecraft.player.getBoundingBox().inflate(48.0D);
        // 引雷落雷波：落雷刻轻微晃动。
        for (RoyalStormWave wave : minecraft.level.getEntitiesOfClass(RoyalStormWave.class, area)) {
            if (!wave.hasSyncedData()) continue;
            active.add(wave.getId());
            if (crossed(wave.getId(), wave.age(0.0F), RoyalStormWave.WARNING_TICKS)) add(0.22F, 1.0D);
        }
        // 特效实体：按种类设定冲击刻与强度，并按距离衰减。
        for (ThunderFx fx : minecraft.level.getEntitiesOfClass(ThunderFx.class, area)) {
            if (!fx.hasSyncedData()) continue;
            active.add(fx.getId());
            double distance = fx.distanceTo(minecraft.player);
            double age = fx.age(0.0F);
            if (fx.kind() == ThunderFx.HIT_BOLT && crossed(fx.getId(), age, 2)) add(0.16F, falloff(distance, 18.0D));
            if (fx.kind() == ThunderFx.SLAM && crossed(fx.getId(), age, 0)) add(0.28F * fx.param(), falloff(distance, 26.0D));
            if (fx.kind() == ThunderFx.LANE_BOLT && crossed(fx.getId(), age, (int) fx.param() + 2))
                add(0.12F, falloff(distance, 20.0D));
            if (fx.kind() == ThunderFx.RELIC_BOLT && crossed(fx.getId(), age, ThunderFx.RELIC_STRIKE_TICK))
                add(0.2F, falloff(distance, 22.0D));
        }
        LAST_AGES.keySet().removeIf(id -> !active.contains(id));
    }

    // 记录年龄并判断本刻是否首次跨过阈值。
    private static boolean crossed(int id, double age, int threshold) {
        double previous = LAST_AGES.getOrDefault(id, -1.0D);
        LAST_AGES.put(id, age);
        return previous < threshold && age >= threshold;
    }

    // 线性距离衰减，超出半径为零。
    private static double falloff(double distance, double radius) {
        return HpsCameraShake.distanceFalloff(distance, radius);
    }

    private static void add(float amount, double scale) {
        if (amount <= 0.0F || scale <= 0.0D) return;
        HpsCameraShake.addTrauma(amount * TRAUMA_SCALE * (float) scale);
    }
}
