package com.custom.teamplugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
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
import org.jetbrains.annotations.NotNull;

import java.util.*;

public class TeamPlugin extends JavaPlugin implements CommandExecutor, Listener {

    // Team Name -> Team Data
    private final Map<String, TeamData> teams = new HashMap<>();
    // Player UUID -> Team Name
    private final Map<UUID, String> playerTeams = new HashMap<>();
    // Invited Player UUID -> Team Name
    private final Map<UUID, String> pendingInvites = new HashMap<>();

    @Override
    public void onEnable() {
        Objects.requireNonNull(getCommand("team")).setExecutor(this);
        getServer().getPluginManager().registerEvents(this, this);
        
        // Reload hone par online players ke nametag update karein
        for (Player player : Bukkit.getOnlinePlayers()) {
            updatePlayerDisplay(player);
        }
        getLogger().info("TeamPlugin successfully enabled!");
    }

    // --- COMMANDS HANDLING ---
    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Ye command sirf players ke liye hai!");
            return true;
        }

        if (args.length == 0) {
            sendHelp(player);
            return true;
        }

        String subCommand = args[0].toLowerCase();

        switch (subCommand) {
            case "create" -> handleCreate(player, args);
            case "invite" -> handleInvite(player, args);
            case "accept" -> handleAccept(player);
            case "disband" -> handleDisband(player);
            case "leave" -> handleLeave(player);
            case "msg" -> handleMsg(player, args);
            default -> sendHelp(player);
        }
        return true;
    }

    private void handleCreate(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(Component.text("Use: /team create <team_name>", NamedTextColor.RED));
            return;
        }
        if (playerTeams.containsKey(player.getUniqueId())) {
            player.sendMessage(Component.text("Aap pehle se ek team me hain!", NamedTextColor.RED));
            return;
        }

        String teamName = args[1];
        if (teams.containsKey(teamName.toLowerCase())) {
            player.sendMessage(Component.text("Ye team name pehle se liya ja chuka hai!", NamedTextColor.RED));
            return;
        }

        TeamData newTeam = new TeamData(teamName, player.getUniqueId());
        teams.put(teamName.toLowerCase(), newTeam);
        playerTeams.put(player.getUniqueId(), teamName.toLowerCase());

        updateAllDisplays();
        player.sendMessage(Component.text("Team '" + teamName + "' successfully ban gayi hai!", NamedTextColor.GREEN));
    }

    private void handleInvite(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(Component.text("Use: /team invite <member_name>", NamedTextColor.RED));
            return;
        }

        String teamKey = playerTeams.get(player.getUniqueId());
        if (teamKey == null) {
            player.sendMessage(Component.text("Aap kisi team me nahi hain!", NamedTextColor.RED));
            return;
        }

        TeamData team = teams.get(teamKey);
        if (!team.leader.equals(player.getUniqueId())) {
            player.sendMessage(Component.text("Sirf team leader hi players ko invite kar sakta hai!", NamedTextColor.RED));
            return;
        }

        Player target = Bukkit.getPlayer(args[1]);
        if (target == null || !target.isOnline()) {
            player.sendMessage(Component.text("Player online nahi hai!", NamedTextColor.RED));
            return;
        }

        if (playerTeams.containsKey(target.getUniqueId())) {
            player.sendMessage(Component.text("Ye player pehle se kisi team me hai!", NamedTextColor.RED));
            return;
        }

        pendingInvites.put(target.getUniqueId(), teamKey);
        player.sendMessage(Component.text(target.getName() + " ko team invite bhej diya gaya hai!", NamedTextColor.GREEN));
        target.sendMessage(Component.text("Aapko '" + team.displayName + "' team me invite kiya gaya hai! Join karne ke liye /team accept type karein.", NamedTextColor.YELLOW));
    }

    private void handleAccept(Player player) {
        String teamKey = pendingInvites.remove(player.getUniqueId());
        if (teamKey == null || !teams.containsKey(teamKey)) {
            player.sendMessage(Component.text("Aapke paas koi valid team invite nahi hai!", NamedTextColor.RED));
            return;
        }

        if (playerTeams.containsKey(player.getUniqueId())) {
            player.sendMessage(Component.text("Aap pehle se ek team me hain!", NamedTextColor.RED));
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
            player.sendMessage(Component.text("Aap kisi team me nahi hain!", NamedTextColor.RED));
            return;
        }

        TeamData team = teams.get(teamKey);
        if (!team.leader.equals(player.getUniqueId())) {
            player.sendMessage(Component.text("Sirf team leader hi team disband kar sakta hai!", NamedTextColor.RED));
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
            player.sendMessage(Component.text("Aap kisi team me nahi hain!", NamedTextColor.RED));
            return;
        }

        TeamData team = teams.get(teamKey);
        if (team.leader.equals(player.getUniqueId())) {
            player.sendMessage(Component.text("Aap leader hain! Team chhodne ke liye /team disband ka use karein.", NamedTextColor.RED));
            return;
        }

        team.members.remove(player.getUniqueId());
        playerTeams.remove(player.getUniqueId());

        updateAllDisplays();
        player.sendMessage(Component.text("Aapne team chhod di hai.", NamedTextColor.YELLOW));
        broadcastToTeam(team, player.getName() + " ne team chhod di hai.");
    }

    private void handleMsg(Player player, String[] args) {
        String teamKey = playerTeams.get(player.getUniqueId());
        if (teamKey == null) {
            player.sendMessage(Component.text("Aap kisi team me nahi hain!", NamedTextColor.RED));
            return;
        }

        if (args.length < 2) {
            player.sendMessage(Component.text("Use: /team msg <message>", NamedTextColor.RED));
            return;
        }

        String message = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        TeamData team = teams.get(teamKey);

        Component formattedMsg = Component.text("[Team Chat] ", NamedTextColor.AQUA)
                .append(Component.text(player.getName() + ": ", NamedTextColor.GOLD))
                .append(Component.text(message, NamedTextColor.WHITE));

        for (UUID memberId : team.members) {
            Player member = Bukkit.getPlayer(memberId);
            if (member != null && member.isOnline()) {
                member.sendMessage(formattedMsg);
            }
        }
    }

    private void broadcastToTeam(TeamData team, String msg) {
        Component text = Component.text("[Team] " + msg, NamedTextColor.YELLOW);
        for (UUID memberId : team.members) {
            Player member = Bukkit.getPlayer(memberId);
            if (member != null && member.isOnline()) {
                member.sendMessage(text);
            }
        }
    }

    private void sendHelp(Player player) {
        player.sendMessage(Component.text("--- Team Commands ---", NamedTextColor.GOLD));
        player.sendMessage(Component.text("/team create <name> - Nayi team banayein", NamedTextColor.YELLOW));
        player.sendMessage(Component.text("/team invite <player> - Player ko invite karein", NamedTextColor.YELLOW));
        player.sendMessage(Component.text("/team accept - Invite accept karein", NamedTextColor.YELLOW));
        player.sendMessage(Component.text("/team leave - Team chhodein", NamedTextColor.YELLOW));
        player.sendMessage(Component.text("/team disband - Team delete karein (Leader only)", NamedTextColor.YELLOW));
        player.sendMessage(Component.text("/team msg <message> - Team chat me baat karein", NamedTextColor.YELLOW));
    }

    // --- EVENTS (NO FRIENDLY FIRE & DISPLAY UPDATE) ---
    @EventHandler
    public void onPlayerDamage(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Player victim && event.getDamager() instanceof Player attacker) {
            String victimTeam = playerTeams.get(victim.getUniqueId());
            String attackerTeam = playerTeams.get(attacker.getUniqueId());

            if (victimTeam != null && victimTeam.equals(attackerTeam)) {
