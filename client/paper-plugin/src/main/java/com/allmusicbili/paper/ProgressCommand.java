package com.allmusicbili.paper;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ProgressCommand implements CommandExecutor, TabCompleter {
    private final AllMusicBiliPlugin plugin;
    private final ProgressStore store;

    ProgressCommand(AllMusicBiliPlugin plugin, ProgressStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(ChatColor.YELLOW + "用法: /" + label + " <list|info <player>|clear>");
                return true;
            }
            show(sender, player.getUniqueId(), player.getName());
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "list" -> {
                if (!sender.hasPermission("allmusicbili.admin")) {
                    sender.sendMessage(ChatColor.RED + "没有权限。");
                    return true;
                }
                var entries = new ArrayList<>(store.all());
                entries.sort(Comparator.comparing(e -> e.getKey().toString()));
                if (entries.isEmpty()) {
                    sender.sendMessage(ChatColor.GRAY + "还没有客户端上报播放进度。");
                    return true;
                }
                sender.sendMessage(ChatColor.AQUA + "AllMusicBili 客户端进度 (" + entries.size() + "):");
                for (Map.Entry<UUID, Progress> entry : entries) {
                    String name = nameOf(entry.getKey());
                    sender.sendMessage(ChatColor.GRAY + "- " + ChatColor.WHITE + name
                            + ChatColor.DARK_GRAY + ": " + ChatColor.RESET + entry.getValue().line());
                }
            }
            case "info" -> {
                if (!sender.hasPermission("allmusicbili.admin")) {
                    sender.sendMessage(ChatColor.RED + "没有权限。");
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(ChatColor.YELLOW + "用法: /" + label + " info <player>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(ChatColor.RED + "玩家不在线: " + args[1]);
                    return true;
                }
                show(sender, target.getUniqueId(), target.getName());
            }
            case "clear" -> {
                if (!sender.hasPermission("allmusicbili.admin")) {
                    sender.sendMessage(ChatColor.RED + "没有权限。");
                    return true;
                }
                store.clear();
                sender.sendMessage(ChatColor.GREEN + "已清空所有客户端播放进度。");
            }
            default -> sender.sendMessage(ChatColor.YELLOW + "用法: /" + label + " <list|info <player>|clear>");
        }
        return true;
    }

    private void show(CommandSender sender, UUID uuid, String name) {
        Progress p = store.get(uuid);
        if (p == null) {
            sender.sendMessage(ChatColor.GRAY + name + " 还没有上报 Bilibili 播放进度。");
            return;
        }
        sender.sendMessage(ChatColor.AQUA + name + ": " + ChatColor.RESET + p.line());
    }

    private String nameOf(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        return player != null ? player.getName() : uuid.toString();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> options = new ArrayList<>();
            options.add("list");
            options.add("info");
            if (sender.hasPermission("allmusicbili.admin")) options.add("clear");
            return options.stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("info")) {
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(s -> s.toLowerCase().startsWith(args[1].toLowerCase()))
                    .toList();
        }
        return List.of();
    }
}
