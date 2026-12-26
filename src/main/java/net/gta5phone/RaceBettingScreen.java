package net.gta5phone;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.gta5phone.RaceLobbyData.LobbyPlayer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Pre-race preparation screen ("Гонка — Подготовка"):
 * - Real live Minecraft beach world in the background (with beach_bg.png fallback)
 * - Compact left "ПОДГОТОВКА" panel (player switcher, helmet toggle, and full Benefactor-Panto Q tuning menu)
 * - Static 3/4 side-view of real benefactor:panto (or 3D fallback) positioned clearly beside the player
 *   so bumper, plate, both wheels, primary/secondary colors, and crew door emblem are all fully visible
 * - 30-second countdown timer in bottom-right corner
 */
public class RaceBettingScreen extends Screen {
    private static final Identifier BEACH_BG = Identifier.of(Gta5PhoneClient.MOD_ID, "textures/gui/beach_bg.png");

    private static final int NAVY_HEADER = 0xEE1D202E;
    private static final int NAVY_ACCENT = 0xFFFFBB53;
    private static final int PANEL_BG = 0xE61E1F30;
    private static final int DIVIDER = 0x33FFFFFF;
    private static final int TEXT_WHITE = 0xFFF8FAFC;
    private static final int TEXT_MUTED = 0xFFCBD5E1;

    private final boolean testMode;
    private final List<LobbyPlayer> players = new ArrayList<>();
    private final UUID localUuid;

    private int focusedIndex = 0;
    private float cameraIndex = 0.0f;

    private float timerSeconds = 30.0f;
    private boolean startingRace = false;
    private float fadeToBlack = 0.0f;
    private boolean previousHudHidden = false;
    private long lastNanos = System.nanoTime();

    // Q-style car tuning menu (Benefactor-Panto exact 64 colors & 16 emblems)
    private int draftPrimary = 10;   // Красный
    private int draftSecondary = 7;  // Ледяной белый
    private int draftEmblem = 0;     // Без эмблемы
    private float savedToastTimer = 0.0f;

    // Cached layout rects
    private int prevBtnX, prevBtnY, prevBtnW, prevBtnH;
    private int nextBtnX, nextBtnY, nextBtnW, nextBtnH;
    private int helmetBtnX, helmetBtnY, helmetBtnW, helmetBtnH;
    private int tuneBoxY, tuneRowH;
    private int primPrevX, primNextX, primY;
    private int secPrevX, secNextX, secY;
    private int embPrevX, embNextX, embY;
    private int tuneBtnW, tuneBtnH;
    private int saveTuneX, saveTuneY, saveTuneW, saveTuneH;
    private int panelX, panelY, panelW;
    private int charAreaX, charAreaY, charAreaW, charAreaH;
    private int timerX, timerY, timerW, timerH;

    public RaceBettingScreen(boolean testMode) {
        this(testMode, 30);
    }

    public RaceBettingScreen(boolean testMode, int serverSeconds) {
        super(Text.literal("Гонка — Подготовка"));
        this.testMode = testMode;
        this.timerSeconds = Math.max(1.0f, (float) serverSeconds);
        MinecraftClient client = MinecraftClient.getInstance();
        this.localUuid = (client != null && client.player != null) ? client.player.getUuid() : null;
    }

    @Override
    protected void init() {
        super.init();
        MinecraftClient client = this.client != null ? this.client : MinecraftClient.getInstance();
        if (client != null && client.options != null) {
            previousHudHidden = client.options.hudHidden;
            client.options.hudHidden = true; // Hide hotbar, crosshair, and hand
        }
        RaceLobbyData.ensureHost(client, testMode);
        this.players.clear();
        this.players.addAll(RaceLobbyData.getLobbyPlayers(testMode));

        if (client != null && client.getServer() != null && client.player != null) {
            MinecraftServer server = client.getServer();
            UUID uuid = client.player.getUuid();
            server.execute(() -> {
                ServerPlayerEntity sp = server.getPlayerManager().getPlayer(uuid);
                if (sp != null) {
                    RaceTrackManager.ensureBeachAndPositionPlayer(server, sp);
                }
            });
        }

        int selfIdx = 0;
        for (int i = 0; i < players.size(); i++) {
            if (players.get(i).uuid().equals(localUuid)) {
                selfIdx = i;
                break;
            }
        }
        this.focusedIndex = selfIdx;
        this.cameraIndex = selfIdx;

        RaceTrackManager.CarConfig initialCfg = RaceLobbyData.getLocalCarConfig();
        this.draftPrimary = initialCfg.primaryColor();
        this.draftSecondary = initialCfg.secondaryColor();
        this.draftEmblem = initialCfg.emblemId();

        computeLayout();
    }

    @Override
    public void removed() {
        MinecraftClient client = this.client != null ? this.client : MinecraftClient.getInstance();
        if (client != null && client.options != null) {
            client.options.hudHidden = previousHudHidden;
        }
        super.removed();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private void computeLayout() {
        panelX = Math.max(12, this.width / 28);
        panelY = 38;
        panelW = Math.min(208, Math.max(166, Math.round(this.width * 0.32f)));

        prevBtnX = panelX + 6;
        prevBtnY = panelY + 21;
        prevBtnW = 16;
        prevBtnH = 16;

        nextBtnX = panelX + panelW - 22;
        nextBtnY = panelY + 21;
        nextBtnW = 16;
        nextBtnH = 16;

        helmetBtnX = panelX + 8;
        helmetBtnY = panelY + 43;
        helmetBtnW = panelW - 16;
        helmetBtnH = 18;

        // Compact Q-style tuning panel immediately below helmet button (never clips on any GUI scale!)
        tuneBoxY = helmetBtnY + helmetBtnH + 6;
        tuneRowH = 16;
        tuneBtnW = 16;
        tuneBtnH = 15;
        primPrevX = panelX + 8;
        primNextX = panelX + panelW - 8 - tuneBtnW;
        primY = tuneBoxY + 15;

        secPrevX = primPrevX;
        secNextX = primNextX;
        secY = primY + tuneRowH + 4;

        embPrevX = primPrevX;
        embNextX = primNextX;
        embY = secY + tuneRowH + 4;

        saveTuneX = panelX + 8;
        saveTuneY = embY + tuneRowH + 6;
        saveTuneW = panelW - 16;
        saveTuneH = 19;

        // Timer rect (bottom-right)
        timerW = 86;
        timerH = 30;
        timerX = this.width - timerW - 14;
        timerY = this.height - timerH - 10;

        // Expanded character + car showcase region (full height down to bottom margin so wheels/bumper NEVER clip!)
        charAreaX = panelX + panelW + 6;
        charAreaY = panelY + 18;
        charAreaW = Math.max(100, this.width - charAreaX - 10);
        charAreaH = Math.max(110, this.height - charAreaY - 6);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        MinecraftClient client = this.client != null ? this.client : MinecraftClient.getInstance();
        if (client != null && client.world != null) {
            context.fillGradient(0, 0, this.width, 58, 0x701D202E, 0x001D202E);
            context.fillGradient(0, this.height - 46, this.width, this.height, 0x001D202E, 0x441E1F30);
        } else {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            context.drawTexture(BEACH_BG, 0, 0, this.width, this.height, 0, 0, 1280, 720, 1280, 720);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = (now - lastNanos) / 1_000_000_000.0f;
        lastNanos = now;
        if (dt < 0.0f) dt = 0.0f;
        if (dt > 0.05f) dt = 0.05f;

        if (savedToastTimer > 0.0f) {
            savedToastTimer = Math.max(0.0f, savedToastTimer - dt);
        }

        computeLayout();

        cameraIndex += (focusedIndex - cameraIndex) * Math.min(1.0f, dt * 8.0f);

        if (!startingRace) {
            timerSeconds = Math.max(0.0f, timerSeconds - dt);
            if (timerSeconds <= 0.0f && testMode) {
                startingRace = true;
                PhoneSounds.play(PhoneSounds.PHONE_SELECT, 1.15f, 0.8f);
            }
        } else {
            fadeToBlack = Math.min(1.0f, fadeToBlack + dt * 1.4f);
            if (fadeToBlack >= 1.0f) {
                MinecraftClient client = this.client != null ? this.client : MinecraftClient.getInstance();
                if (client != null) {
                    int lobbyCount = Math.max(1, players.size());
                    client.setScreen(null);
                    RaceSessionClient.beginRaceFromBetting(client, lobbyCount, testMode);
                }
                return;
            }
        }

        this.renderBackground(context, mouseX, mouseY, delta);
        renderPlayersRowClipped(context);

        MatrixStack uiMatrices = context.getMatrices();
        uiMatrices.push();
        uiMatrices.translate(0.0f, 0.0f, 300.0f);

        renderHeaderAndPanel(context, mouseX, mouseY);
        renderFocusedNameplate(context);
        renderTimerCorner(context);

        if (fadeToBlack > 0.001f) {
            int alpha = Math.round(fadeToBlack * 255.0f);
            context.fill(0, 0, this.width, this.height, (alpha << 24) | 0x000000);
            if (fadeToBlack > 0.45f) {
                drawCenteredScaledText(context, "ЗАГРУЗКА ТРАССЫ...", this.width / 2.0f, this.height / 2.0f - 4, 1.3f, TEXT_WHITE, true);
            }
        }
        uiMatrices.pop();
    }

    private void renderPlayersRowClipped(DrawContext context) {
        if (players.isEmpty()) {
            return;
        }
        int focusCenterX = charAreaX + charAreaW / 2;
        int modelCenterY = charAreaY + Math.round(charAreaH * 0.44f);
        float spacing = Math.max(110.0f, charAreaW * 0.44f);

        // Generous scissor extending all the way to bottom margin so wheels/bumper are never clipped
        context.enableScissor(charAreaX, charAreaY, charAreaX + charAreaW, charAreaY + charAreaH);
        for (int i = 0; i < players.size(); i++) {
            float rel = i - cameraIndex;
            if (Math.abs(rel) > 2.4f) {
                continue;
            }
            LobbyPlayer p = players.get(i);
            boolean isFocused = (i == focusedIndex);
            boolean isSelf = p.uuid().equals(localUuid);

            float scale = isFocused
                    ? Math.min(54.0f, charAreaH * 0.30f)
                    : Math.min(44.0f, charAreaH * 0.24f);
            int depthYOffset = isFocused ? 0 : Math.round(Math.abs(rel) * 6.0f);
            int baseScreenX = Math.round(focusCenterX + rel * spacing);
            // When viewing self, shift player slightly right & car cleanly to the left so door emblem is unobstructed!
            int playerX = isSelf ? (baseScreenX + Math.round(scale * 0.92f)) : baseScreenX;

            if (isSelf) {
                int carX = baseScreenX - Math.round(scale * 0.68f);
                // Raised higher above bottom margin so bumper, license plate, and both wheels are 100% visible
                int carGroundY = modelCenterY + depthYOffset + Math.round(scale * 0.72f);
                float carScale = Math.max(28.0f, scale * 0.78f);
                Car3DPreviewRenderer.renderRealOrFallback(
                        context,
                        carX,
                        carGroundY,
                        carScale,
                        draftPrimary,
                        draftSecondary,
                        draftEmblem
                );
            }

            boolean showHelmet = testMode ? (isSelf && RaceLobbyData.isLocalHelmetOn()) : RaceLobbyData.isHelmetOn(p.uuid());
            float facingYaw = MathHelper.clamp(-rel * 18.0f, -22.0f, 22.0f);

            int sw = Math.round(scale * 0.50f);
            int sy = modelCenterY + depthYOffset + Math.round(scale * 0.96f);
            context.fill(playerX - sw, sy, playerX + sw, sy + 4, 0x44000000);

            PlayerSkinModelRenderer.render(
                    context,
                    p.skinTextures(),
                    playerX,
                    modelCenterY + depthYOffset,
                    scale,
                    facingYaw,
                    0.0f,
                    showHelmet,
                    -8.0f
            );
        }
        context.disableScissor();
    }

    private void renderFocusedNameplate(DrawContext context) {
        if (players.isEmpty()) {
            return;
        }
        LobbyPlayer focused = players.get(MathHelper.clamp(focusedIndex, 0, players.size() - 1));
        boolean isSelf = focused.uuid().equals(localUuid);
        float scale = Math.min(54.0f, charAreaH * 0.30f);
        int focusCenterX = charAreaX + charAreaW / 2 + (isSelf ? Math.round(scale * 0.92f) : 0);
        int modelCenterY = charAreaY + Math.round(charAreaH * 0.44f);
        int tagY = Math.min(this.height - 22, modelCenterY + Math.round(scale * 1.04f));
        String tag = focused.name();
        int tw = this.textRenderer.getWidth(tag) + 16;
        context.fill(focusCenterX - tw / 2, tagY, focusCenterX + tw / 2, tagY + 14, NAVY_HEADER);
        context.fill(focusCenterX - tw / 2, tagY, focusCenterX + tw / 2, tagY + 1, NAVY_ACCENT);
        drawCenteredScaledText(context, tag, focusCenterX, tagY + 3.5f, 0.82f, TEXT_WHITE, true);
    }

    private void renderHeaderAndPanel(DrawContext context, int mouseX, int mouseY) {
        MatrixStack m = context.getMatrices();
        m.push();
        m.translate(panelX, 9, 0);
        m.scale(1.38f, 1.38f, 1.0f);
        context.drawText(this.textRenderer, "Гонка — Подготовка", 0, 0, TEXT_WHITE, true);
        m.pop();

        drawScaledText(context, "Стрелочки ← → — осмотреть игроков  •  Тюнинг и шлем доступны на своём персонаже",
                panelX, 24, 0.68f, 0xFFE2E8F0, true);

        // Right-side "ПЕРСОНАЖ" navy header strip
        context.fill(charAreaX, panelY, charAreaX + charAreaW, panelY + 16, NAVY_HEADER);
        drawCenteredScaledText(context, "ПЕРСОНАЖ", charAreaX + charAreaW / 2.0f, panelY + 4.5f, 0.80f, TEXT_WHITE, true);

        // Left "ПОДГОТОВКА" panel (completely replaces old betting menu!)
        LobbyPlayer focused = players.isEmpty() ? null : players.get(MathHelper.clamp(focusedIndex, 0, players.size() - 1));
        boolean isSelf = focused != null && focused.uuid().equals(localUuid);
        int panelH = isSelf ? (saveTuneY + saveTuneH + 8 - panelY) : 44;
        context.fill(panelX, panelY, panelX + panelW, panelY + panelH, PANEL_BG);
        context.fill(panelX, panelY, panelX + panelW, panelY + 16, NAVY_HEADER);
        drawCenteredScaledText(context, "ПОДГОТОВКА", panelX + panelW / 2.0f, panelY + 4.5f, 0.80f, TEXT_WHITE, true);

        boolean hovPrev = isInside(mouseX, mouseY, prevBtnX, prevBtnY, prevBtnW, prevBtnH);
        boolean hovNext = isInside(mouseX, mouseY, nextBtnX, nextBtnY, nextBtnW, nextBtnH);
        context.fill(prevBtnX, prevBtnY, prevBtnX + prevBtnW, prevBtnY + prevBtnH, hovPrev ? NAVY_ACCENT : 0xFF282A3E);
        context.fill(nextBtnX, nextBtnY, nextBtnX + nextBtnW, nextBtnY + nextBtnH, hovNext ? NAVY_ACCENT : 0xFF282A3E);
        drawCenteredScaledText(context, "<", prevBtnX + prevBtnW / 2.0f, prevBtnY + 4.5f, 0.80f, TEXT_WHITE, true);
        drawCenteredScaledText(context, ">", nextBtnX + nextBtnW / 2.0f, nextBtnY + 4.5f, 0.80f, TEXT_WHITE, true);
        String focusName = focused != null ? focused.name() : "—";
        drawCenteredScaledText(context, focusName, panelX + panelW / 2.0f, prevBtnY + 4.5f, 0.80f, TEXT_WHITE, true);

        if (isSelf) {
            context.fill(panelX + 6, panelY + 40, panelX + panelW - 6, panelY + 41, DIVIDER);

            boolean helmetOn = RaceLobbyData.isLocalHelmetOn();
            boolean hovH = isInside(mouseX, mouseY, helmetBtnX, helmetBtnY, helmetBtnW, helmetBtnH);
            int hBg = hovH ? 0xFFE09F3E : (helmetOn ? 0xFF8C5D18 : 0xFF282A3E);
            context.fill(helmetBtnX, helmetBtnY, helmetBtnX + helmetBtnW, helmetBtnY + helmetBtnH, hBg);
            context.fill(helmetBtnX, helmetBtnY, helmetBtnX + helmetBtnW, helmetBtnY + 1, 0x55FFFFFF);
            String hText = helmetOn ? "Снять шлем" : "Надеть шлем";
            drawCenteredScaledText(context, hText, helmetBtnX + helmetBtnW / 2.0f, helmetBtnY + 5.5f, 0.76f, TEXT_WHITE, true);

            // Q-style Benefactor-Panto tuning menu
            context.fill(panelX + 4, tuneBoxY, panelX + panelW - 4, saveTuneY + saveTuneH + 4, 0xF01D202E);
            context.fill(panelX + 4, tuneBoxY, panelX + panelW - 4, tuneBoxY + 12, 0xEE1D202E);
            context.fill(panelX + 4, tuneBoxY, panelX + panelW - 4, tuneBoxY + 1, 0xFFFFBB53);
            drawCenteredScaledText(context, "ТЮНИНГ PANTO [Q]", panelX + panelW / 2.0f, tuneBoxY + 3.0f, 0.64f, 0xFFFFD07B, true);

            drawColorTuneRow(context, mouseX, mouseY, primY, "Осн:", draftPrimary, primPrevX, primNextX);
            drawColorTuneRow(context, mouseX, mouseY, secY, "Доп:", draftSecondary, secPrevX, secNextX);
            drawEmblemTuneRow(context, mouseX, mouseY, embY, draftEmblem, embPrevX, embNextX);

            boolean hovSave = isInside(mouseX, mouseY, saveTuneX, saveTuneY, saveTuneW, saveTuneH);
            boolean dirty = isTuningDirty();
            int sBg = (savedToastTimer > 0.0f) ? 0xFF15803D : (hovSave ? 0xFFFFBB53 : (dirty ? 0xFFE09F3E : 0xFF8C5D18));
            context.fill(saveTuneX, saveTuneY, saveTuneX + saveTuneW, saveTuneY + saveTuneH, sBg);
            context.fill(saveTuneX, saveTuneY, saveTuneX + saveTuneW, saveTuneY + 1, 0x66FFFFFF);
            String sLabel = (savedToastTimer > 0.0f) ? "Сохранено ✓" : "Сохранить";
            drawCenteredScaledText(context, sLabel, saveTuneX + saveTuneW / 2.0f, saveTuneY + 5.5f, 0.78f, TEXT_WHITE, true);
        }
    }

    private void renderTimerCorner(DrawContext context) {
        int sec = Math.max(0, (int) Math.ceil(timerSeconds));
        String timeText = String.format("0:%02d", sec);
        context.fill(timerX, timerY, timerX + timerW, timerY + timerH, 0xEE1D202E);
        context.fill(timerX, timerY, timerX + timerW, timerY + 2, sec <= 5 ? 0xFFEF4444 : NAVY_ACCENT);
        drawCenteredScaledText(context, "СТАРТ ЧЕРЕЗ", timerX + timerW / 2.0f, timerY + 4, 0.56f, TEXT_MUTED, false);
        int tCol = sec <= 5 ? 0xFFF87171 : TEXT_WHITE;
        drawCenteredScaledText(context, timeText, timerX + timerW / 2.0f, timerY + 13, 1.25f, tCol, true);
    }

    private boolean isTuningDirty() {
        RaceTrackManager.CarConfig saved = RaceLobbyData.getLocalCarConfig();
        return saved.primaryColor() != draftPrimary
                || saved.secondaryColor() != draftSecondary
                || saved.emblemId() != draftEmblem;
    }

    private void drawColorTuneRow(DrawContext context, int mouseX, int mouseY, int y, String prefix, int colorIdx, int prevX, int nextX) {
        int cIdx = Math.floorMod(colorIdx, RaceTrackManager.CAR_COLORS.length);
        int cRgb = 0xFF000000 | RaceTrackManager.CAR_COLORS[cIdx];
        String cName = RaceTrackManager.CAR_COLOR_NAMES[cIdx];

        boolean hovP = isInside(mouseX, mouseY, prevX, y, tuneBtnW, tuneBtnH);
        boolean hovN = isInside(mouseX, mouseY, nextX, y, tuneBtnW, tuneBtnH);
        context.fill(prevX, y, prevX + tuneBtnW, y + tuneBtnH, hovP ? NAVY_ACCENT : 0xFF282A3E);
        context.fill(nextX, y, nextX + tuneBtnW, y + tuneBtnH, hovN ? NAVY_ACCENT : 0xFF282A3E);
        drawCenteredScaledText(context, "<", prevX + tuneBtnW / 2.0f, y + 4.0f, 0.72f, TEXT_WHITE, true);
        drawCenteredScaledText(context, ">", nextX + tuneBtnW / 2.0f, y + 4.0f, 0.72f, TEXT_WHITE, true);

        int midX0 = prevX + tuneBtnW + 2;
        int midX1 = nextX - 2;
        context.fill(midX0, y, midX1, y + tuneBtnH, 0xFF1D202E);
        drawScaledText(context, prefix, midX0 + 3, y + 4.5f, 0.60f, TEXT_MUTED, false);
        int swX = midX0 + 24;
        context.fill(swX, y + 3, swX + 9, y + 12, 0xFFFFFFFF);
        context.fill(swX + 1, y + 4, swX + 8, y + 11, cRgb);
        drawScaledText(context, cName, swX + 12, y + 4.5f, 0.60f, TEXT_WHITE, false);
    }

    private void drawEmblemTuneRow(DrawContext context, int mouseX, int mouseY, int y, int emblemId, int prevX, int nextX) {
        int eId = Math.floorMod(emblemId, RaceTrackManager.EMBLEM_NAMES.length);
        String eName = RaceTrackManager.EMBLEM_NAMES[eId];

        boolean hovP = isInside(mouseX, mouseY, prevX, y, tuneBtnW, tuneBtnH);
        boolean hovN = isInside(mouseX, mouseY, nextX, y, tuneBtnW, tuneBtnH);
        context.fill(prevX, y, prevX + tuneBtnW, y + tuneBtnH, hovP ? NAVY_ACCENT : 0xFF282A3E);
        context.fill(nextX, y, nextX + tuneBtnW, y + tuneBtnH, hovN ? NAVY_ACCENT : 0xFF282A3E);
        drawCenteredScaledText(context, "<", prevX + tuneBtnW / 2.0f, y + 4.0f, 0.72f, TEXT_WHITE, true);
        drawCenteredScaledText(context, ">", nextX + tuneBtnW / 2.0f, y + 4.0f, 0.72f, TEXT_WHITE, true);

        int midX0 = prevX + tuneBtnW + 2;
        int midX1 = nextX - 2;
        context.fill(midX0, y, midX1, y + tuneBtnH, 0xFF1D202E);
        drawScaledText(context, "Эмб:", midX0 + 3, y + 4.5f, 0.60f, TEXT_MUTED, false);
        if (eId > 0) {
            int badgeRgb = 0xFF000000 | RaceTrackManager.EMBLEM_COLORS[eId];
            int bx = midX0 + 24;
            context.fill(bx, y + 3, bx + 9, y + 12, 0xFF0F172A);
            context.fill(bx + 1, y + 4, bx + 8, y + 11, badgeRgb);
            drawScaledText(context, eName, bx + 12, y + 4.5f, 0.58f, TEXT_WHITE, false);
        } else {
            drawScaledText(context, eName, midX0 + 24, y + 4.5f, 0.58f, 0xFF94A3B8, false);
        }
    }

    private void saveCarConfig() {
        int p = Math.floorMod(draftPrimary, RaceTrackManager.CAR_COLORS.length);
        int s = Math.floorMod(draftSecondary, RaceTrackManager.CAR_COLORS.length);
        int e = Math.floorMod(draftEmblem, RaceTrackManager.EMBLEM_NAMES.length);
        RaceLobbyData.setLocalCarConfig(p, s, e);
        MinecraftClient client = this.client != null ? this.client : MinecraftClient.getInstance();
        if (client != null && client.player != null) {
            RaceTrackManager.setPlayerCarConfig(client.player.getUuid(), p, s, e);
        }
        if (!testMode) {
            try {
                ClientPlayNetworking.send(new RaceNetwork.SelectCarConfigPayload(p, s, e));
            } catch (Throwable ignored) {
            }
        }
        savedToastTimer = 1.8f;
        PhoneSounds.play(PhoneSounds.PHONE_SELECT, 1.18f, 0.72f);
    }

    private void shiftFocus(int delta) {
        if (players.isEmpty()) {
            return;
        }
        focusedIndex = (focusedIndex + delta + players.size()) % players.size();
        PhoneSounds.play(PhoneSounds.PHONE_NAV, 1.0f, 0.6f);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (startingRace) {
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (isInside(mouseX, mouseY, prevBtnX, prevBtnY, prevBtnW, prevBtnH)) {
                shiftFocus(-1);
                return true;
            }
            if (isInside(mouseX, mouseY, nextBtnX, nextBtnY, nextBtnW, nextBtnH)) {
                shiftFocus(1);
                return true;
            }
            LobbyPlayer focused = players.isEmpty() ? null : players.get(focusedIndex);
            if (focused != null && focused.uuid().equals(localUuid)) {
                if (isInside(mouseX, mouseY, helmetBtnX, helmetBtnY, helmetBtnW, helmetBtnH)) {
                    RaceLobbyData.toggleLocalHelmet();
                    if (!testMode) {
                        try {
                            ClientPlayNetworking.send(new RaceNetwork.ToggleHelmetPayload(RaceLobbyData.isLocalHelmetOn()));
                        } catch (Throwable ignored) {
                        }
                    }
                    PhoneSounds.play(PhoneSounds.PHONE_SELECT, 1.0f, 0.65f);
                    return true;
                }
                if (isInside(mouseX, mouseY, primPrevX, primY, tuneBtnW, tuneBtnH)) {
                    draftPrimary = Math.floorMod(draftPrimary - 1, RaceTrackManager.CAR_COLORS.length);
                    PhoneSounds.play(PhoneSounds.PHONE_NAV, 0.9f, 0.58f);
                    return true;
                }
                if (isInside(mouseX, mouseY, primNextX, primY, tuneBtnW, tuneBtnH)) {
                    draftPrimary = Math.floorMod(draftPrimary + 1, RaceTrackManager.CAR_COLORS.length);
                    PhoneSounds.play(PhoneSounds.PHONE_NAV, 1.1f, 0.58f);
                    return true;
                }
                if (isInside(mouseX, mouseY, secPrevX, secY, tuneBtnW, tuneBtnH)) {
                    draftSecondary = Math.floorMod(draftSecondary - 1, RaceTrackManager.CAR_COLORS.length);
                    PhoneSounds.play(PhoneSounds.PHONE_NAV, 0.9f, 0.58f);
                    return true;
                }
                if (isInside(mouseX, mouseY, secNextX, secY, tuneBtnW, tuneBtnH)) {
                    draftSecondary = Math.floorMod(draftSecondary + 1, RaceTrackManager.CAR_COLORS.length);
                    PhoneSounds.play(PhoneSounds.PHONE_NAV, 1.1f, 0.58f);
                    return true;
                }
                if (isInside(mouseX, mouseY, embPrevX, embY, tuneBtnW, tuneBtnH)) {
                    draftEmblem = Math.floorMod(draftEmblem - 1, RaceTrackManager.EMBLEM_NAMES.length);
                    PhoneSounds.play(PhoneSounds.PHONE_NAV, 0.92f, 0.58f);
                    return true;
                }
                if (isInside(mouseX, mouseY, embNextX, embY, tuneBtnW, tuneBtnH)) {
                    draftEmblem = Math.floorMod(draftEmblem + 1, RaceTrackManager.EMBLEM_NAMES.length);
                    PhoneSounds.play(PhoneSounds.PHONE_NAV, 1.12f, 0.58f);
                    return true;
                }
                if (isInside(mouseX, mouseY, saveTuneX, saveTuneY, saveTuneW, saveTuneH)) {
                    saveCarConfig();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (startingRace) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_LEFT) {
            shiftFocus(-1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT) {
            shiftFocus(1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            LobbyPlayer focused = players.isEmpty() ? null : players.get(focusedIndex);
            if (focused != null && focused.uuid().equals(localUuid)) {
                saveCarConfig();
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private void drawScaledText(DrawContext context, String text, float x, float y, float scale, int color, boolean shadow) {
        MatrixStack m = context.getMatrices();
        m.push();
        m.translate(x, y, 0.0f);
        m.scale(scale, scale, 1.0f);
        context.drawText(this.textRenderer, text, 0, 0, color, shadow);
        m.pop();
    }

    private void drawCenteredScaledText(DrawContext context, String text, float centerX, float y, float scale, int color, boolean shadow) {
        MatrixStack m = context.getMatrices();
        m.push();
        m.translate(centerX, y, 0.0f);
        m.scale(scale, scale, 1.0f);
        int tw = this.textRenderer.getWidth(text);
        context.drawText(this.textRenderer, text, -tw / 2, 0, color, shadow);
        m.pop();
    }
}
