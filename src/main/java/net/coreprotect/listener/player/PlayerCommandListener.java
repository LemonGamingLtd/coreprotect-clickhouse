package net.coreprotect.listener.player;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;

import net.coreprotect.config.Config;
import net.coreprotect.consumer.Queue;
import net.coreprotect.utility.CensoredChat;

public final class PlayerCommandListener extends Queue implements Listener {

    // The event only holds the current text, so the typed text is kept here until the command is logged.
    private static final Map<PlayerCommandPreprocessEvent, String> TYPED_COMMANDS = new ConcurrentHashMap<>();

    /**
     * Remembers each command as the player typed it, before the chat filter replaces blocked words with {@code ***}.
     *
     * <p>Call this from {@code onLoad}. The chat filter also listens at LOWEST, and listeners with the same priority run
     * in the order they were registered, so this has to be registered before any plugin is enabled. The plugin manager
     * refuses plugins that aren't enabled yet, hence the handler list.
     */
    public static void rememberTypedCommands(Plugin plugin) {
        PlayerCommandPreprocessEvent.getHandlerList().register(new RegisteredListener(new Listener() {}, (listener, event) -> {
            final PlayerCommandPreprocessEvent commandEvent = (PlayerCommandPreprocessEvent) event;
            TYPED_COMMANDS.put(commandEvent, commandEvent.getMessage());
        }, EventPriority.LOWEST, plugin, false));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        final String typed = TYPED_COMMANDS.remove(event);
        Player player = event.getPlayer();
        if (Config.getConfig(player.getWorld()).PLAYER_COMMANDS) {
            long timestamp = System.currentTimeMillis() / 1000L;
            // Remember which words were filtered, so lookups can show them as *** with the typed word on hover.
            final String command = typed == null ? event.getMessage() : CensoredChat.markCommand(typed, event.getMessage());
            Queue.queuePlayerCommand(player, command, timestamp, event.isCancelled());
        }

        /*
        if (Config.getGlobal().ENTITY_KILLS && player.hasPermission("bukkit.command.kill")) {
            EntityDeathListener.parseEntityKills(event.getMessage());
        }
        */
    }

    /*
    @EventHandler(priority = EventPriority.MONITOR)
    public void onServerCommand(ServerCommandEvent event) {
        if (Config.getGlobal().ENTITY_KILLS && event.getCommand().toLowerCase(Locale.ROOT).startsWith("kill")) {
            EntityDeathListener.parseEntityKills(event.getCommand());
        }
    }
    */

}
