package bili.progress;

import com.coloryr.allmusic.server.core.AllMusic;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 运行时桥接 Bukkit/Paper，不引入 Bukkit 编译依赖：
 * - 用 AllMusic 插件实例注册 allmusic_bili:progress 的 incoming/outgoing 通道；
 * - 动态注册 /allmusicbili 命令（PluginCommand 构造器包私有，只能反射）。
 * 非 Bukkit 服务端（Fabric 等）会静默跳过。
 */
public final class ProgressBridge {
    private static final String CHANNEL = "allmusic_bili:progress";
    private static final String COMMAND = "allmusicbili";
    private static final String ADMIN_PERMISSION = "allmusicbili.admin";
    private static final ProgressStore STORE = new ProgressStore();
    private static final AtomicBoolean ATTEMPTED = new AtomicBoolean();

    private static volatile boolean tracking = true;
    private static volatile boolean debug;
    private static volatile boolean available;

    private ProgressBridge() {
    }

    public static void configure(boolean enabled, boolean debugEnabled) {
        debug = debugEnabled;
        if (tracking != enabled) {
            tracking = enabled;
            if (!enabled) STORE.clear();
        }
    }

    static boolean isTracking() {
        return tracking;
    }

    static void debug(String message) {
        if (debug) {
            AllMusic.log.data("<light_purple>[BiliAPI][DEBUG]<gray>" + message);
        }
    }

    public static void install() {
        if (!tracking || available || !ATTEMPTED.compareAndSet(false, true)) return;
        synchronized (ProgressBridge.class) {
            if (!tracking || available) return;
            try {
                installBukkit();
                available = true;
                AllMusic.log.data("<light_purple>[BiliAPI]<yellow>进度跟踪已启用：通道 "
                        + CHANNEL + "，命令 /" + COMMAND);
            } catch (Throwable e) {
                AllMusic.log.data("<light_purple>[BiliAPI]<yellow>未启用 Bukkit 进度跟踪（"
                        + e.getClass().getSimpleName() + ": " + e.getMessage() + "）");
            }
        }
    }

    private static void installBukkit() throws Exception {
        Class<?> bukkitClass = Class.forName("org.bukkit.Bukkit");
        Object pluginManager = bukkitClass.getMethod("getPluginManager").invoke(null);
        Class<?> pluginManagerClass = Class.forName("org.bukkit.plugin.PluginManager");
        Object plugin = pluginManagerClass.getMethod("getPlugin", String.class)
                .invoke(pluginManager, "allmusic");
        if (plugin == null) {
            plugin = pluginManagerClass.getMethod("getPlugin", String.class)
                    .invoke(pluginManager, "AllMusic");
        }
        if (plugin == null) {
            throw new IllegalStateException("找不到 AllMusic 插件实例");
        }

        Object server = bukkitClass.getMethod("getServer").invoke(null);
        Class<?> serverClass = Class.forName("org.bukkit.Server");
        Class<?> pluginClass = Class.forName("org.bukkit.plugin.Plugin");
        Class<?> messengerClass = Class.forName("org.bukkit.plugin.messaging.Messenger");
        Class<?> listenerClass = Class.forName("org.bukkit.plugin.messaging.PluginMessageListener");
        Class<?> playerClass = Class.forName("org.bukkit.entity.Player");

        Object messenger = serverClass.getMethod("getMessenger").invoke(server);
        Method playerName = playerClass.getMethod("getName");
        Object listener = Proxy.newProxyInstance(ProgressBridge.class.getClassLoader(),
                new Class<?>[]{listenerClass}, new ListenerHandler(playerName));
        messengerClass.getMethod("registerIncomingPluginChannel",
                pluginClass, String.class, listenerClass)
                .invoke(messenger, plugin, CHANNEL, listener);
        try {
            messengerClass.getMethod("registerOutgoingPluginChannel", pluginClass, String.class)
                    .invoke(messenger, plugin, CHANNEL);
        } catch (NoSuchMethodException e) {
            debug("Messenger 不支持 registerOutgoingPluginChannel");
        }

        Object commandMap = serverClass.getMethod("getCommandMap").invoke(server);
        Class<?> commandMapClass = Class.forName("org.bukkit.command.CommandMap");
        Object existing = commandMapClass.getMethod("getCommand", String.class)
                .invoke(commandMap, COMMAND);
        if (existing != null) {
            debug("命令 /" + COMMAND + " 已存在，跳过动态注册");
            return;
        }

        Class<?> commandClass = Class.forName("org.bukkit.command.Command");
        Class<?> pluginCommandClass = Class.forName("org.bukkit.command.PluginCommand");
        Constructor<?> constructor = pluginCommandClass.getDeclaredConstructor(String.class, pluginClass);
        constructor.setAccessible(true);
        Object command = constructor.newInstance(COMMAND, plugin);

        Class<?> executorClass = Class.forName("org.bukkit.command.CommandExecutor");
        Class<?> tabClass = Class.forName("org.bukkit.command.TabCompleter");
        Object handler = Proxy.newProxyInstance(ProgressBridge.class.getClassLoader(),
                new Class<?>[]{executorClass, tabClass}, new CommandHandler());
        pluginCommandClass.getMethod("setExecutor", executorClass).invoke(command, handler);
        pluginCommandClass.getMethod("setTabCompleter", tabClass).invoke(command, handler);
        try {
            commandClass.getMethod("setAliases", List.class).invoke(command, Arrays.asList("amb"));
            commandClass.getMethod("setDescription", String.class)
                    .invoke(command, "查看 AllMusic 客户端 B 站播放进度");
            commandClass.getMethod("setUsage", String.class)
                    .invoke(command, "/" + COMMAND + " [self|list|info <玩家>|clear]");
        } catch (ReflectiveOperationException e) {
            debug("设置命令描述失败：" + e.getMessage());
        }
        commandMapClass.getMethod("register", String.class, commandClass)
                .invoke(commandMap, COMMAND, command);
    }

    private static final class ListenerHandler implements InvocationHandler {
        private final Method playerName;

        private ListenerHandler(Method playerName) {
            this.playerName = playerName;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            String name = method.getName();
            if ("onPluginMessageReceived".equals(name)) {
                if (args == null || args.length < 3) return null;
                if (!CHANNEL.equals(args[0])) return null;
                Object player = args[1];
                byte[] payload = (byte[]) args[2];
                if (player == null || payload == null) return null;
                try {
                    String playerNameValue = (String) playerName.invoke(player);
                    if (playerNameValue != null) {
                        STORE.update(playerNameValue, payload);
                    }
                } catch (ReflectiveOperationException e) {
                    debug("读取玩家名失败：" + e.getMessage());
                }
                return null;
            }
            return objectMethod(proxy, method, args);
        }
    }

    private static final class CommandHandler implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            String name = method.getName();
            if ("onCommand".equals(name)) {
                if (args == null || args.length < 4) return false;
                Object sender = args[0];
                String[] commandArgs = (String[]) args[3];
                return handleCommand(sender, commandArgs == null ? new String[0] : commandArgs);
            }
            if ("onTabComplete".equals(name)) {
                if (args == null || args.length < 4) return Collections.emptyList();
                Object sender = args[0];
                String[] commandArgs = (String[]) args[3];
                return handleTab(sender, commandArgs == null ? new String[0] : commandArgs);
            }
            return objectMethod(proxy, method, args);
        }
    }

    private static Object objectMethod(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "toString":
                return "AllMusicBiliProgressBridge";
            case "hashCode":
                return System.identityHashCode(proxy);
            case "equals":
                return args != null && args.length == 1 && proxy == args[0];
            default:
                return null;
        }
    }

    private static boolean handleCommand(Object sender, String[] args) {
        String sub = args.length == 0 ? "self" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "self":
            case "me":
                show(sender, STORE.get(playerName(sender)));
                return true;
            case "list":
                if (!requireAdmin(sender)) return true;
                list(sender);
                return true;
            case "info":
                if (!requireAdmin(sender)) return true;
                if (args.length < 2) {
                    AllMusic.side.sendMessage(sender, "<light_purple>[BiliAPI]<gray>用法：/"
                            + COMMAND + " info <玩家>");
                    return true;
                }
                Object target = AllMusic.side.getPlayer(args[1]);
                String targetName = target == null ? args[1] : AllMusic.side.getPlayerName(target);
                show(sender, STORE.get(targetName));
                return true;
            case "clear":
                if (!requireAdmin(sender)) return true;
                STORE.clear();
                AllMusic.side.sendMessage(sender, "<light_purple>[BiliAPI]<green>已清空所有进度记录");
                return true;
            case "help":
                help(sender);
                return true;
            default:
                AllMusic.side.sendMessage(sender, "<light_purple>[BiliAPI]<red>未知子命令：" + sub);
                help(sender);
                return true;
        }
    }

    private static void show(Object sender, PlayerProgress progress) {
        if (progress == null) {
            AllMusic.side.sendMessage(sender, "<light_purple>[BiliAPI]<gray>没有该玩家的播放记录");
            return;
        }
        AllMusic.side.sendMessage(sender, safe("[BiliAPI] " + progress.line()));
    }

    private static void list(Object sender) {
        Collection<PlayerProgress> all = STORE.all();
        if (all.isEmpty()) {
            AllMusic.side.sendMessage(sender, "<light_purple>[BiliAPI]<gray>暂无进度记录");
            return;
        }
        List<PlayerProgress> sorted = new ArrayList<>();
        for (PlayerProgress progress : all) {
            if (AllMusic.side.getPlayer(progress.playerName()) != null) {
                sorted.add(progress);
            }
        }
        sorted.sort((a, b) -> a.playerName().compareToIgnoreCase(b.playerName()));
        if (sorted.isEmpty()) {
            AllMusic.side.sendMessage(sender, "<light_purple>[BiliAPI]<gray>暂无在线玩家的进度记录");
            return;
        }
        AllMusic.side.sendMessage(sender, "<light_purple>[BiliAPI]<yellow>当前在线进度（" + sorted.size() + "）：");
        for (PlayerProgress progress : sorted) {
            AllMusic.side.sendMessage(sender, safe("  " + progress.line()));
        }
    }

    private static void help(Object sender) {
        AllMusic.side.sendMessage(sender, "<light_purple>[BiliAPI]<yellow>用法：/"
                + COMMAND + " [self|list|info <玩家>|clear]");
        AllMusic.side.sendMessage(sender, "<light_purple>[BiliAPI]<gray>self 查看自己；list/info/clear 需要管理员");
    }

    private static boolean requireAdmin(Object sender) {
        if (AllMusic.side.checkPermission(sender, ADMIN_PERMISSION)) {
            return true;
        }
        AllMusic.side.sendMessage(sender, "<light_purple>[BiliAPI]<red>权限不足，需要 "
                + ADMIN_PERMISSION);
        return false;
    }

    /** 转义 MiniMessage 标签，避免玩家标题里的 < > 被当作格式。 */
    private static String safe(String text) {
        return text.replace("\\", "\\\\").replace("<", "\\<");
    }

    private static String playerName(Object sender) {
        if (AllMusic.side.isPlayer(sender)) {
            String name = AllMusic.side.getPlayerName(sender);
            if (name != null) return name;
        }
        return "CONSOLE";
    }

    private static List<String> handleTab(Object sender, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length <= 1) {
            options.add("self");
            options.add("list");
            options.add("info");
            options.add("clear");
            options.add("help");
            return filter(options, args.length == 0 ? "" : args[0]);
        }
        if (args[0].equalsIgnoreCase("info") && args.length == 2) {
            for (Object player : AllMusic.side.getPlayers()) {
                String name = AllMusic.side.getPlayerName(player);
                if (name != null) options.add(name);
            }
            return filter(options, args[1]);
        }
        return Collections.emptyList();
    }

    private static List<String> filter(List<String> options, String prefix) {
        String lower = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(lower)) {
                result.add(option);
            }
        }
        return result;
    }
}
