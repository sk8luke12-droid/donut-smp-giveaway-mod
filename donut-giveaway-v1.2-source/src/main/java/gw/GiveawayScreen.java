package gw;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class GiveawayScreen extends Screen {
    private static final String[] NAMES = {"Draw", "Battle", "Hot/Cold", "Closest", "Math", "Scramble", "Typing", "Trivia"};
    private static final String[] HELP = {
        "Pay $1 to enter, one random winner", "Pay $1, knocked out one by one",
        "Guess 1-100 with higher/lower hints", "Nearest to a secret 1-1000",
        "First to solve the sum", "First to unscramble the word",
        "First to type the code", "First correct answer"};
    private StringWidget status, players;

    public GiveawayScreen() { super(Component.literal("Donut Giveaway")); }

    @Override
    protected void init() {
        int x = width / 2 - 150, y = height / 2 - 100;
        text(x, y + 8, Component.literal("✦ DONUT GIVEAWAY ✦").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        var modes = Giveaway.Mode.values();
        for (int i = 0; i < modes.length; i++) {
            var m = modes[i];
            Button tab = button(x + 8 + (i % 4) * 72, y + 24 + (i / 4) * 22, 68, NAMES[i], () -> {
                Giveaway.mode = m;
                rebuildWidgets();
            });
            tab.active = m != Giveaway.mode && !Giveaway.running();
        }
        text(x, y + 74, Component.literal(HELP[Giveaway.mode.ordinal()]).withStyle(ChatFormatting.AQUA));
        text(x + 40, y + 92, 55, Component.literal("Prize"));
        box(x + 108, y + 88, Giveaway.prize, v -> Giveaway.prize = v);
        text(x + 40, y + 114, 55, Component.literal("Seconds"));
        box(x + 108, y + 110, Giveaway.seconds, v -> Giveaway.seconds = v);
        button(x + 8, y + 136, 140, "▶ Start", () -> {
            if (!Giveaway.running()) { Giveaway.start(); rebuildWidgets(); }
        });
        button(x + 152, y + 136, 140, "■ Stop", () -> { Giveaway.endsAt = 0; rebuildWidgets(); });
        status = text(x, y + 160, Component.empty());
        players = text(x, y + 173, Component.empty());
        button(x + 80, y + 188, 140, "$ Pay winner", () -> {
            if (!Giveaway.winner.isEmpty())
                minecraft.gui.setScreen(new ChatScreen("/pay " + Giveaway.winner + " " + Giveaway.prize, false));
        });
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = width / 2 - 150, y = height / 2 - 100;
        g.fill(x - 2, y - 2, x + 302, y + 214, 0xFFFFAA00);
        g.fill(x, y, x + 300, y + 212, 0xF0181820);
        g.fill(x, y + 70, x + 300, y + 71, 0xFF444455);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override
    public void tick() {
        long left = Math.max(0, (Giveaway.endsAt - System.currentTimeMillis()) / 1000);
        status.setMessage(Giveaway.winner.isEmpty()
            ? Component.literal("Time: " + left + "s   Players: " + Giveaway.entries.size())
            : Component.literal("Winner: " + Giveaway.winner).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
        String list = String.join(", ", Giveaway.entries);
        players.setMessage(Component.literal(list.length() > 45 ? list.substring(0, 45) + "..." : list)
            .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // Left-aligned text, inset 8px.
    private StringWidget text(int x, int y, Component c) {
        return text(x, y, 284, c);
    }

    private StringWidget text(int x, int y, int w, Component c) {
        return addRenderableWidget(new StringWidget(x + 8, y, w, 12, c, font));
    }

    private void box(int x, int y, String value, java.util.function.Consumer<String> save) {
        EditBox box = new EditBox(font, x, y, 140, 18, Component.empty());
        box.setValue(value);
        box.setResponder(save);
        addRenderableWidget(box);
    }

    private Button button(int x, int y, int w, String label, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, w, 20).build());
    }
}
