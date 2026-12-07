package com.claudex;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypeFilter;

import java.util.ArrayList;
import java.util.List;

public class ClaudexMain implements ModInitializer {
    public static final EntityType<HelperEntity> HELPER = Registry.register(
            Registries.ENTITY_TYPE, Identifier.of("claudex", "helper"),
            EntityType.Builder.create(HelperEntity::new, SpawnGroup.CREATURE)
                    .dimensions(0.6f, 1.8f)
                    .build("claudex_helper"));

    @Override
    public void onInitialize() {
        FabricDefaultAttributeRegistry.register(HELPER, HelperEntity.createHelperAttributes());

        CommandRegistrationCallback.EVENT.register((d, reg, env) -> d.register(
                CommandManager.literal("helper")
                        .then(CommandManager.literal("spawn").executes(c -> spawn(c.getSource())))
                        .then(CommandManager.literal("follow").executes(c -> setMode(c.getSource(), HelperEntity.Mode.FOLLOW, null, "Иду за вами.")))
                        .then(CommandManager.literal("stay").executes(c -> setMode(c.getSource(), HelperEntity.Mode.STAY, null, "Стою на месте.")))
                        .then(CommandManager.literal("tp").executes(c -> tp(c.getSource())))
                        .then(CommandManager.literal("dismiss").executes(c -> dismiss(c.getSource())))
                        .then(CommandManager.literal("gather")
                                .then(CommandManager.argument("list", StringArgumentType.greedyString())
                                        .executes(c -> gather(c.getSource(), StringArgumentType.getString(c, "list")))))));
    }

    private static HelperEntity find(ServerCommandSource src, ServerPlayerEntity p) {
        for (ServerWorld w : src.getServer().getWorlds()) {
            List<? extends HelperEntity> l = w.getEntitiesByType(
                    TypeFilter.instanceOf(HelperEntity.class), h -> p.getUuid().equals(h.ownerUuid));
            if (!l.isEmpty()) return l.get(0);
        }
        return null;
    }

    private static int say(ServerCommandSource src, String msg) {
        src.sendFeedback(() -> Text.literal("[Помощник] " + msg), false);
        return 1;
    }

    private static int spawn(ServerCommandSource src) throws CommandSyntaxException {
        ServerPlayerEntity p = src.getPlayerOrThrow();
        HelperEntity old = find(src, p);
        if (old != null) old.discard();
        ServerWorld w = p.getServerWorld();
        HelperEntity h = HELPER.create(w);
        if (h == null) return say(src, "Не удалось создать помощника.");
        h.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), p.getYaw(), 0);
        h.ownerUuid = p.getUuid();
        h.setCustomName(Text.literal("Помощник"));
        h.setCustomNameVisible(true);
        h.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        h.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0.0f);
        w.spawnEntity(h);
        return say(src, "Привет! Я с вами. Команды: /helper follow, stay, gather <ресурсы>, tp, dismiss");
    }

    private static int setMode(ServerCommandSource src, HelperEntity.Mode m, List<Target> t, String msg) throws CommandSyntaxException {
        HelperEntity h = find(src, src.getPlayerOrThrow());
        if (h == null) return say(src, "Помощника нет. Призовите: /helper spawn");
        h.setBehavior(m, t);
        return say(src, msg);
    }

    private static int gather(ServerCommandSource src, String list) throws CommandSyntaxException {
        List<Target> t = new ArrayList<>();
        for (String s : list.split("[,\\s]+")) {
            if (s.isBlank()) continue;
            try { t.add(Target.valueOf(s.trim().toUpperCase())); }
            catch (IllegalArgumentException e) { return say(src, "Неизвестный ресурс: " + s); }
        }
        if (t.isEmpty()) return say(src, "Укажите ресурсы, например: /helper gather coal,iron,wood");
        return setMode(src, HelperEntity.Mode.GATHER, t, "Собираю: " + list);
    }

    private static int tp(ServerCommandSource src) throws CommandSyntaxException {
        ServerPlayerEntity p = src.getPlayerOrThrow();
        HelperEntity h = find(src, p);
        if (h == null) return say(src, "Помощника нет. Призовите: /helper spawn");
        if (h.getWorld() != p.getWorld()) return spawn(src);
        h.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), p.getYaw(), 0);
        h.getNavigation().stop();
        return say(src, "Я здесь.");
    }

    private static int dismiss(ServerCommandSource src) throws CommandSyntaxException {
        HelperEntity h = find(src, src.getPlayerOrThrow());
        if (h == null) return say(src, "Помощника нет.");
        h.discard();
        return say(src, "До встречи!");
    }
}
