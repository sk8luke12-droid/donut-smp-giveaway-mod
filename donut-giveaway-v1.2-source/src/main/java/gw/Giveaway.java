package gw;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import java.util.regex.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

public class Giveaway implements ClientModInitializer {
    public enum Mode { DRAW, BATTLE, HOT_COLD, CLOSEST, MATH, UNSCRAMBLE, TYPE_CODE, TRIVIA }
    public static Mode mode = Mode.DRAW;
    public static String prize = "100000", seconds = "60", winner = "", answer = "";
    public static final Set<String> entries = new LinkedHashSet<>();
    public static long endsAt = 0;
    private static boolean fighting = false;
    private static long lastHint = 0;
    private static final Random RANDOM = new Random();
    private static final Map<String, Integer> guesses = new LinkedHashMap<>();
    private static final String[] WORDS = {"diamond", "netherite", "creeper", "spawner", "shulker", "beacon", "elytra", "villager"};
    private static final String[][] TRIVIA = {
        {"What mob drops ender pearls?", "enderman"},
        {"What do you use to mine obsidian besides netherite?", "diamond pickaxe"},
        {"What item saves you from death?", "totem"},
        {"What dimension has ghasts?", "nether"},
        {"What food do you use to breed cows?", "wheat"}};
    // Matches "Name: message" with any rank in front. Edit if DonutSMP chat differs.
    private static final Pattern CHAT = Pattern.compile("(\\.?[A-Za-z0-9_]{3,16})\\s*[:»]\\s*(.+)$");

    // Matches "Name paid you $ 1". Anchored at the start, so typed chat cannot fake it.
    private static final Pattern PAID = Pattern.compile(
        "^(\\.?[A-Za-z0-9_]{3,16}) (?:has )?(?:paid|sent) you[\\s\\u00a0]*\\$?[\\s\\u00a0]*([0-9][0-9,.]*)[kKmMbB]?\\b", Pattern.CASE_INSENSITIVE);

    static void paid(String line) {
        Matcher m = PAID.matcher(line.replaceAll("§.", "").trim());
        if (!running() || fighting || (mode != Mode.DRAW && mode != Mode.BATTLE) || !m.find()) return;
        try {
            if (Double.parseDouble(m.group(2).replace(",", "")) >= 1) entries.add(m.group(1));
        } catch (NumberFormatException ignored) {}
    }

    @Override
    public void onInitializeClient() {
        KeyMapping open = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.donutgiveaway.open", InputConstants.KEY_G, KeyMapping.Category.MISC));
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> { if (!overlay) { paid(msg.getString()); read(msg.getString()); } });
        ClientReceiveMessageEvents.CHAT.register((msg, signed, sender, params, time) -> read(msg.getString()));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (open.consumeClick()) mc.gui.setScreen(new GiveawayScreen());
            if (running() && System.currentTimeMillis() >= endsAt) finish();
        });
    }

    public static boolean running() { return endsAt > 0; }

    static void say(String text) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.connection.sendChat(text);
    }

    public static void start() {
        int time;
        try { time = Math.max(10, Integer.parseInt(seconds.trim())); }
        catch (NumberFormatException e) { return; }
        if (!prize.matches("[0-9]+(\\.[0-9]+)?[kKmMbB]?")) return;
        entries.clear();
        guesses.clear();
        fighting = false;
        winner = "";
        endsAt = System.currentTimeMillis() + time * 1000L;
        String how;
        if (mode == Mode.HOT_COLD) {
            answer = String.valueOf(1 + RANDOM.nextInt(100));
            how = "Guess 1-100, I will say higher or lower!";
        } else if (mode ==
