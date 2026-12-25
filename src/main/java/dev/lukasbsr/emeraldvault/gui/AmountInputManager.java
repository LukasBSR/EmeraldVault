package dev.lukasbsr.emeraldvault.gui;

import dev.lukasbsr.emeraldvault.EmeraldVault;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class AmountInputManager {

    private final EmeraldVault plugin;
    private final GUIManager guiManager;
    private final Map<UUID, String> pendingChat = new ConcurrentHashMap<>();
    private final Map<UUID, SignInputSession> pendingSigns = new ConcurrentHashMap<>();
    private AmountInputHandler amountInputHandler;

    public AmountInputManager(EmeraldVault plugin, GUIManager guiManager) {
        this.plugin = plugin;
        this.guiManager = guiManager;
    }

    public void openSignInput(Player player, String action) {
        clearPendingChat(player.getUniqueId());
        clearPendingSign(player.getUniqueId());

        Location location = hiddenSignLocation(player);
        BlockData originalData = location.getBlock().getBlockData();
        SignInputSession session = new SignInputSession(action, location, originalData);
        pendingSigns.put(player.getUniqueId(), session);

        if (!openFakeSignEditor(player, location)) {
            pendingSigns.remove(player.getUniqueId());
            openChatInput(player, action);
            return;
        }

        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            SignInputSession current = pendingSigns.get(player.getUniqueId());
            if (current == session) clearPendingSign(player.getUniqueId());
        }, 20L * 60L);
    }

    public void openChatInput(Player player, String action) {
        pendingChat.put(player.getUniqueId(), action);
        player.sendMessage("§8§m                                        ");
        player.sendMessage("  §6Enter amount §8(§7supports §f1k§7, §f1.5k§7, §f1m§8)");
        player.sendMessage("  §8Type §ccancel §8to go back");
        player.sendMessage("§8§m                                        ");

        try {
            Object nmsPlayer = player.getClass().getMethod("getHandle").invoke(player);
            Object connection = nmsPlayer.getClass().getField("connection").get(nmsPlayer);
            Class<?> packetClass = Class.forName("net.minecraft.network.protocol.game.ClientboundOpenChatScreenPacket");
            Object packet = packetClass.getConstructor(String.class).newInstance("");
            for (java.lang.reflect.Method m : connection.getClass().getMethods()) {
                if (m.getName().equals("send") && m.getParameterCount() == 1) {
                    m.invoke(connection, packet);
                    break;
                }
            }
        } catch (Exception ignored) {}
    }

    public String getPendingChat(UUID uuid) {
        return pendingChat.get(uuid);
    }

    public void clearPendingChat(UUID uuid) {
        pendingChat.remove(uuid);
    }

    public void clearPendingSign(UUID uuid) {
        SignInputSession session = pendingSigns.remove(uuid);
        Player player = plugin.getServer().getPlayer(uuid);
        if (session != null && player != null) {
            player.sendBlockChange(session.location(), session.originalData());
        }
        if (player != null) removeSignPacketHandler(player);
    }

    public void clearAll() {
        for (UUID uuid : pendingChat.keySet()) clearPendingChat(uuid);
        for (UUID uuid : pendingSigns.keySet()) clearPendingSign(uuid);
    }

    public void setAmountInputHandler(AmountInputHandler amountInputHandler) {
        this.amountInputHandler = amountInputHandler;
    }

    public void submitInput(Player player, String action, long amount) {
        if (amountInputHandler != null) {
            amountInputHandler.handle(player, action, String.valueOf(amount));
        }
    }

    private boolean openFakeSignEditor(Player player, Location location) {
        try {
            injectSignPacketHandler(player);

            Object pos = blockPos(location);
            player.sendBlockChange(location, Material.OAK_SIGN.createBlockData());
            player.sendSignChange(location, new String[]{"", "^^^^^^^^", "Amount", "1k / all"});

            Object openPacket = Class.forName("net.minecraft.network.protocol.game.ClientboundOpenSignEditorPacket")
                    .getConstructor(Class.forName("net.minecraft.core.BlockPos"), boolean.class)
                    .newInstance(pos, true);
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                try {
                    sendPacket(player, openPacket);
                } catch (ReflectiveOperationException ex) {
                    SignInputSession session = pendingSigns.get(player.getUniqueId());
                    String action = session != null ? session.action() : null;
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    plugin.getLogger().warning("Could not send fake sign open packet: "
                            + cause.getClass().getSimpleName() + ": " + String.valueOf(cause.getMessage()));
                    clearPendingSign(player.getUniqueId());
                    if (action != null) openChatInput(player, action);
                }
            }, 2L);
            return true;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            plugin.getLogger().warning("Could not open fake sign input: "
                    + cause.getClass().getSimpleName() + ": " + String.valueOf(cause.getMessage()));
            removeSignPacketHandler(player);
            return false;
        }
    }

    private Object blockPos(Location location) throws ReflectiveOperationException {
        return Class.forName("net.minecraft.core.BlockPos")
                .getConstructor(int.class, int.class, int.class)
                .newInstance(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    private Location hiddenSignLocation(Player player) {
        Location base = player.getLocation().getBlock().getLocation();
        return new Location(player.getWorld(), base.getBlockX(), base.getBlockY(), base.getBlockZ());
    }

    private void sendPacket(Player player, Object packet) throws ReflectiveOperationException {
        Object handle = player.getClass().getMethod("getHandle").invoke(player);
        Object connection = handle.getClass().getField("connection").get(handle);
        for (java.lang.reflect.Method method : connection.getClass().getMethods()) {
            if (method.getName().equals("send") && method.getParameterCount() == 1) {
                method.invoke(connection, packet);
                return;
            }
        }
        throw new NoSuchMethodException("connection.send(Packet)");
    }

    private void reopenAmountInput(Player player, String action) {
        if (action.startsWith("TRANSFER:")) {
            guiManager.openTransfer(player);
            return;
        }
        switch (action) {
            case "DEPOSIT" -> guiManager.openDepositAmount(player);
            case "WITHDRAW" -> guiManager.openWithdrawAmount(player);
            case "SAVINGS_DEPOSIT" -> guiManager.openSavingsDepositAmount(player);
            case "SAVINGS_WITHDRAW" -> guiManager.openSavingsWithdrawAmount(player);
            default -> guiManager.openMain(player);
        }
    }

    private void injectSignPacketHandler(Player player) throws ReflectiveOperationException {
        Channel channel = playerChannel(player);
        String handlerName = signHandlerName(player);
        if (channel.pipeline().get(handlerName) != null) return;

        channel.pipeline().addBefore("packet_handler", handlerName, new ChannelDuplexHandler() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
                if (handleSignUpdatePacket(player, msg)) return;
                super.channelRead(ctx, msg);
            }
        });
    }

    private boolean handleSignUpdatePacket(Player player, Object packet) {
        if (!packet.getClass().getName().equals("net.minecraft.network.protocol.game.ServerboundSignUpdatePacket")) {
            return false;
        }

        UUID uuid = player.getUniqueId();
        SignInputSession session = pendingSigns.get(uuid);
        if (session == null) return false;

        try {
            Object pos = packet.getClass().getMethod("getPos").invoke(packet);
            int x = ((Number) pos.getClass().getMethod("getX").invoke(pos)).intValue();
            int y = ((Number) pos.getClass().getMethod("getY").invoke(pos)).intValue();
            int z = ((Number) pos.getClass().getMethod("getZ").invoke(pos)).intValue();
            if (x != session.location().getBlockX() || y != session.location().getBlockY() || z != session.location().getBlockZ()) {
                return false;
            }

            String[] lines = (String[]) packet.getClass().getMethod("getLines").invoke(packet);
            Optional<String> input = Optional.ofNullable(lines.length > 0 ? lines[0] : null)
                    .map(String::trim)
                    .filter(line -> !line.isBlank());
            pendingSigns.remove(uuid);
            removeSignPacketHandler(player);

            plugin.getServer().getScheduler().runTask(plugin, () -> {
                player.sendBlockChange(session.location(), session.originalData());
                if (amountInputHandler == null) return;
                if (input.isPresent()) {
                    amountInputHandler.handle(player, session.action(), input.get());
                } else {
                    reopenAmountInput(player, session.action());
                }
            });
            return true;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            plugin.getLogger().warning("Could not read fake sign input: " + ex.getMessage());
            return false;
        }
    }

    private Channel playerChannel(Player player) throws ReflectiveOperationException {
        Object handle = player.getClass().getMethod("getHandle").invoke(player);
        Object listener = handle.getClass().getField("connection").get(handle);
        Object connection = field(listener.getClass(), "connection").get(listener);
        return (Channel) field(connection.getClass(), "channel").get(connection);
    }

    private Field field(Class<?> type, String name) throws NoSuchFieldException {
        Class<?> current = type;
        while (current != null) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private void removeSignPacketHandler(Player player) {
        try {
            Channel channel = playerChannel(player);
            String handlerName = signHandlerName(player);
            if (channel.pipeline().get(handlerName) == null) return;
            channel.eventLoop().execute(() -> {
                if (channel.pipeline().get(handlerName) != null) channel.pipeline().remove(handlerName);
            });
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    private String signHandlerName(Player player) {
        return "emeraldvault_sign_" + player.getUniqueId();
    }

    @FunctionalInterface
    public interface AmountInputHandler {
        void handle(Player player, String action, String message);
    }

    private record SignInputSession(String action, Location location, BlockData originalData) {}
}
