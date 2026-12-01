package com.custom.teamplugin;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.*;

import java.util.*;

public class TeamPlugin extends JavaPlugin implements CommandExecutor, Listener {

    private final Map<String, TeamData> teams = new HashMap<>();
    private final Map<UUID, String> playerTeams = new HashMap<>();
    private final Map<UUID, String> pendingInvites = new HashMap<>();

    @Override
    public void onEnable() {
        Objects.requireNonNull(getCommand("team")).setExecutor(this);
        getServer().getPluginManager().registerEvents(this, this);

        for (Player player : Bukkit.getOnlinePlayers()) {
            updatePlayerDisplay(player);
        }
        getLogger().info("TeamPlugin successfully enabled!");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Ye command sirf players ke liye hai!");
            return true;
        }

        List<String> argList = Arrays.asList(args);
        if (argList.isEmpty()) {
            sendHelp(player);
            return true;
        }

        String subCommand = argList.get(0).toLowerCase();

        switch (subCommand) {
            case "create" -> handleCreate(player, argList);
            case "invite" -> handleInvite(player, argList);
            case "accept" -> handleAccept(player);
            case "disband" -> handleDisband(player);
            case "leave" -> handleLeave(player);
            case "msg" -> handleMsg(player, argList);
            default -> sendHelp(player);
        }
        return true;
    }

    private void handleCreate(Player player, List<String> args) {
        if (args.size() < 2) {
            player.sendMessage(ChatColor.RED + "Use: /team create <team_name>");
            return;
        }
        if (playerTeams.containsKey(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "Aap pehle se ek team me hain!");
            return;
        }

        String teamName = args.get(1);
        if (teams.containsKey(teamName.toLowerCase())) {
            player.sendMessage(ChatColor.RED + "Ye team name pehle se liya ja chuka hai!");
            return;
        }

        TeamData newTeam = new TeamData(teamName, player.getUniqueId());
        teams.put(teamName.toLowerCase(), newTeam);
        playerTeams.put(player.getUniqueId(), teamName.toLowerCase());

        updateAllDisplays();
        player.sendMessage(ChatColor.GREEN + "Team '" + teamName + "' successfully ban gayi hai!");
    }

    private void handleInvite(Player player, List<String> args) {
        if (args.size() < 2) {
            player.sendMessage(ChatColor.RED + "Use: /team invite <member_name>");
            return;
        }

        String teamKey = playerTeams.get(player.getUniqueId());
        if (teamKey == null) {
            player.sendMessage(ChatColor.RED + "Aap kisi team me nahi hain!");
            return;
        }

        TeamData team = teams.get(teamKey);
        if (!team.leader.equals(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "Sirf team leader hi players ko invite kar sakta hai!");
            return;
        }

        Player target = Bukkit.getPlayer(args.get(1));
        if (target == null || !target.isOnline()) {
            player.sendMessage(ChatColor.RED + "Player online nahi hai!");
            return;
        }

        if (playerTeams.containsKey(target.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "Ye player pehle se kisi team me hai!");
            return;
        }

        pendingInvites.put(target.getUniqueId(), teamKey);
        player.sendMessage(ChatColor.GREEN + target.getName() + " ko team invite bhej diya gaya hai!");
        target.sendMessage(ChatColor.YELLOW + "Aapko '" + team.displayName + "' team me invite kiya gaya hai! Join karne ke liye /team accept type karein.");
    }

    private void handleAccept(Player player) {
        String teamKey = pendingInvites.remove(player.getUniqueId());
        if (teamKey == null || !teams.containsKey(teamKey)) {
            player.sendMessage(ChatColor.RED + "Aapke paas koi valid team invite nahi hai!");
            return;
        }

        if (playerTeams.containsKey(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "Aap pehle se ek team me hain!");
            return;
        }

        TeamData team = teams.get(teamKey);
        team.members.add(player.getUniqueId());
        playerTeams.put(player.getUniqueId(), teamKey);

        updateAllDisplays();
        broadcastToTeam(team, player.getName() + " ne team join kar li hai!");
    }

    private void handleDisband(Player player) {
        String teamKey = playerTeams.get(player.getUniqueId());
        if (teamKey == null) {
            player.sendMessage(ChatColor.RED + "Aap kisi team me nahi hain!");
            return;
        }

        TeamData team = teams.get(teamKey);
        if (!team.leader.equals(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "Sirf team leader hi team disband kar sakta hai!");
            return;
        }

        broadcastToTeam(team, "Team leader ne team ko disband (khatam) kar diya hai!");

        for (UUID memberId : team.members) {
            playerTeams.remove(memberId);
        }
        teams.remove(teamKey);

        updateAllDisplays();
    }

    private void handleLeave(Player player) {
        String teamKey = playerTeams.get(player.getUniqueId());
        if (teamKey == null) {
            player.sendMessage(ChatColor.RED + "Aap kisi team me nahi hain!");
            return;
        }

        TeamData team = teams.get(teamKey);
        if (team.leader.equals(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "Aap leader hain! Team chhodne ke liye /team disband ka use karein.");
            return;
        }

        team.members.remove(player.getUniqueId());
        playerTeams.remove(player.getUniqueId());

        updateAllDisplays();
        player.sendMessage(ChatColor.YELLOW + "Aapne team chhod di hai.");
        broadcastToTeam(team, player.getName() + " ne team chhod di hai.");
    }

    private void handleMsg(Player player, List<String> args) {
        String teamKey = playerTeams.get(player.getUniqueId());
        if (teamKey == null) {
            player.sendMessage(ChatColor.RED + "Aap kisi team me nahi hain!");
            return;
        }

        if (args.size() < 2) {
            player.sendMessage(ChatColor.RED + "Use: /team msg <message>");
            return;
        }

        String message = String.join(" ", args.subList(1, args.size()));
        TeamData team = teams.get(teamKey);

        String formattedMsg = ChatColor.AQUA + "[Team Chat] " + ChatColor.GOLD + player.getName() + ": " + ChatColor.WHITE + message;

        for (UUID memberId : team.members) {
            Player member = Bukkit.getPlayer(memberId);
            if (member != null && member.isOnline()) {
                member.sendMessage(formattedMsg);
            }
        }
    }

    private void broadcastToTeam(TeamData team, String msg) {
        String text = ChatColor.YELLOW + "[Team] " + msg;
        for (UUID memberId : team.members) {
            Player member = Bukkit.getPlayer(memberId);
            if (member != null && member.isOnline()) {
                member.sendMessage(text);
            }
        }
    }

    private void sendHelp(Player player) {
        player.sendMessage(ChatColor.GOLD + "--- Team Commands ---");
        player.sendMessage(ChatColor.YELLOW + "/team create <name> - Nayi team banayein");
        player.sendMessage(ChatColor.YELLOW + "/team invite <player> - Player ko invite karein");
        player.sendMessage(ChatColor.YELLOW + "/team accept - Invite accept karein");
        player.sendMessage(ChatColor.YELLOW + "/team leave - Team chhodein");
        player.sendMessage(ChatColor.YELLOW + "/team disband - Team delete karein (Leader only)");
        player.sendMessage(ChatColor.YELLOW + "/team msg <message> - Team chat me baat karein");
    }

    @EventHandler
    public void onPlayerDamage(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Player victim && event.getDamager() instanceof Player attacker) {
            String victimTeam = playerTeams.get(victim.getUniqueId());
            String attackerTeam = playerTeams.get(attacker.getUniqueId());

            if (victimTeam != null && victimTeam.equals(attackerTeam)) {
                event.setCancelled(true);
                attacker.sendMessage(ChatColor.RED + "Aap apne team member ko nahi maar sakte!");
            }
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        updateAllDisplays();
    }

    private void updateAllDisplays() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            updatePlayerDisplay(player);
        }
    }

    private void updatePlayerDisplay(Player viewer) {
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();

        Objective obj = board.registerNewObjective("teamDisplay", Criteria.DUMMY, ChatColor.RED + "⚔️ team = ");
        obj.setDisplaySlot(DisplaySlot.BELOW_NAME);

        for (Player target : Bukkit.getOnlinePlayers()) {
            String teamKey = playerTeams.get(target.getUniqueId());
            String teamDisplay = (teamKey != null) ? teams.get(teamKey).displayName : "None";

Team sbTeam = board.registerNewTeam("t_" + target.getName());
sbTeam.setSuffix(ChatColor.GOLD + teamDisplay);
sbTeam.addEntry(target.getName());
Score score = obj.getScore(target.getName());
score.setScore(0);
}
viewer.setScoreboard(board);
}
private static class TeamData {
final String displayName;
final UUID leader;
final Set members = new HashSet<>();
TeamData(String displayName, UUID leader) {
this.displayName = displayName;
this.leader = leader;
this.members.add(leader);
}
}
}
