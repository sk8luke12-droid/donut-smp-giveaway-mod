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
    private static final Pattern CHAT = Pattern.compile("(\\.?[A-Za-z0-9_]{3,16})\\s*[:»]\\s*(.+)$");
    private static final Pattern PAID = Pattern.compile(
        "(\\.?[A-Za-z0-9_]{3,16}) +(?:has )?(?:paid|sent) +you[^0-9]{0,8}([0-9][0-9,.]*)", Pattern.CASE_INSENSITIVE);

    static void paid(String raw) {
        String line = raw.replaceAll("§.", "").replace('\u00a0', ' ').trim();
        if (line.toLowerCase().contains("paid you")) System.out.println("[Giveaway] saw: " + line);
        Matcher m = PAID.matcher(line);
        if (!running() || fighting || (mode != Mode.DRAW && mode != Mode.BATTLE) || !m.find()) return;
        // A colon before the name means a player typed it in chat, so ignore it.
        String before = line.substring(0, m.start());
        if (before.contains(":") || before.contains("»")) return;
        try {
            if (Double.parseDouble(m.group(2).replace(",", "")) >= 1) entries.add(m.group(1));
        } catch (NumberFormatException ignored) {}
    }

    @Override
    public void onInitializeClient() {
        KeyMapping open = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.donutgiveaway.open", InputConstants.KEY_G, KeyMapping.Category.MISC));
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
            paid(msg.getString());
            if (!overlay) read(msg.getString());
        });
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
        } else if (mode == Mode.MATH) {
            int a = 10 + RANDOM.nextInt(90), b = 10 + RANDOM.nextInt(90);
            answer = String.valueOf(a + b);
            how = "First to answer " + a + " + " + b + " wins!";
        } else if (mode == Mode.CLOSEST) {
            answer = String.valueOf(1 + RANDOM.nextInt(1000));
            how = "Guess 1-1000, closest wins! One guess each.";
        } else if (mode == Mode.UNSCRAMBLE) {
            answer = WORDS[RANDOM.nextInt(WORDS.length)];
            List<String> letters = new ArrayList<>(Arrays.asList(answer.split("")));
            do { Collections.shuffle(letters); } while (String.join("", letters).equals(answer));
            how = "Unscramble: " + String.join("", letters);
        } else if (mode == Mode.TYPE_CODE) {
            answer = Integer.toString(100000 + RANDOM.nextInt(900000), 36).toUpperCase();
            how = "First to type " + answer + " wins!";
        } else if (mode == Mode.TRIVIA) {
            String[] q = TRIVIA[RANDOM.nextInt(TRIVIA.length)];
            answer = q[1];
            how = q[0];
        } else {
            answer = "";
            var player = Minecraft.getInstance().player;
            String me = player == null ? "" : player.getName().getString();
            how = "Entry $1, one per player: /pay " + me + " 1" + (mode == Mode.BATTLE ? " (last one standing wins)" : " (random winner)");
        }
        say("GIVEAWAY " + prize + "! " + how + " " + time + "s");
    }

    static void read(String line) {
        Matcher m = CHAT.matcher(line);
        var player = Minecraft.getInstance().player;
        if (!running() || !m.find() || player == null) return;
        String name = m.group(1), text = m.group(2).trim();
        if (name.equalsIgnoreCase(player.getName().getString())) return;
        if (mode == Mode.DRAW || mode == Mode.BATTLE) {
            // Entry is by payment, handled in paid().
        } else if (mode == Mode.CLOSEST) {
            if (text.matches("\\d{1,4}") && guesses.putIfAbsent(name, Integer.parseInt(text)) == null) entries.add(name);
        } else {
            entries.add(name);
            if (text.equalsIgnoreCase(answer)) { winner = name; announce(); }
            else if (mode == Mode.HOT_COLD && text.matches("\\d{1,3}") && System.currentTimeMillis() - lastHint > 4000) {
                lastHint = System.currentTimeMillis();
                say(name + ": go " + (Integer.parseInt(text) < Integer.parseInt(answer) ? "higher!" : "lower!"));
            }
        }
    }

    public static void finish() {
        if (mode == Mode.DRAW) { reroll(); return; }
        if (mode == Mode.BATTLE) {
            if (entries.size() > 1) {
                if (fighting) {
                    List<String> alive = new ArrayList<>(entries);
                    String out = alive.get(RANDOM.nextInt(alive.size()));
                    entries.remove(out);
                    if (entries.size() > 1) say(out + " was knocked out! " + entries.size() + " left");
                }
                fighting = true;
                if (entries.size() > 1) { endsAt = System.currentTimeMillis() + 4000; return; }
            }
            reroll();
            return;
        }
        endsAt = 0;
        if (mode == Mode.CLOSEST && !guesses.isEmpty()) {
            int target = Integer.parseInt(answer);
            winner = Collections.min(guesses.entrySet(),
                Comparator.comparingInt((Map.Entry<String, Integer> e) -> Math.abs(e.getValue() - target))).getKey();
            say("The number was " + answer + "!");
            announce();
            return;
        }
        say("Time is up, nobody got it. Answer: " + answer);
    }

    public static void reroll() {
        endsAt = 0;
        if (entries.isEmpty()) return;
        List<String> list = new ArrayList<>(entries);
        winner = list.get(RANDOM.nextInt(list.size()));
        announce();
    }

    private static void announce() {
        endsAt = 0;
        say(winner + " won the " + prize + " giveaway!");
    }
}
