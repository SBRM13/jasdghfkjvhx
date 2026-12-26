package net.gta5phone;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

public final class PhoneRenderer {
    private static final Identifier TELEGRAM_IMAGE = Identifier.of(
            Gta5PhoneClient.MOD_ID, "textures/gui/telegram_image.png"
    );
    // Exact original dimensions of the embedded Telegram screenshot
    private static final int TELEGRAM_IMG_W = 367;
    private static final int TELEGRAM_IMG_H = 472;

    static final int ACCENT = 0xFFFFBB53;
    static final int ACCENT_BRIGHT = 0xFFFFD07B;
    static final int ACCENT_DARK = 0xFF8C5D18;
    static final int BG_HEADER = 0xEE1D202E;
    static final int BG_BODY = 0xE61E1F30;
    static final int FRAME_GOLD = 0xFF3A352A;

    private PhoneRenderer() {
    }

    static int computePhoneHeight(int winH) {
        return Math.max(164, Math.min(224, Math.round(winH * 0.55f)));
    }

    static int computePhoneWidth(int phoneH) {
        return Math.max(94, Math.round(phoneH * 0.56f));
    }

    public static void render(DrawContext context, RenderTickCounter tickCounter) {
        PhoneState.update();
        if (!PhoneState.shouldRender()) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.currentScreen instanceof MusicPhoneScreen) {
            return;
        }
        if (client == null || client.textRenderer == null) {
            return;
        }

        TextRenderer tr = client.textRenderer;
        int winW = context.getScaledWindowWidth();
        int winH = context.getScaledWindowHeight();

        int phoneH = computePhoneHeight(winH);
        int phoneW = computePhoneWidth(phoneH);

        int marginX = 10;
        int marginY = 8;

        float slide = PhoneState.getSlideEased();
        int baseX = winW - phoneW - marginX;
        int baseY = winH - phoneH - marginY;
        int offsetY = Math.round((1.0f - slide) * (phoneH + marginY + 24));

        int px = baseX;
        int py = baseY + offsetY;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        // Soft drop shadow behind chassis
        fillRounded(context, px + 3, py + 4, phoneW, phoneH, 10, 0x55000000);
        fillRounded(context, px + 1, py + 2, phoneW + 1, phoneH + 1, 10, 0x44000000);

        // Side physical buttons (volume & power)
        context.fill(px - 2, py + 32, px, py + 44, 0xFF394252);
        context.fill(px - 2, py + 48, px, py + 60, 0xFF394252);
        context.fill(px + phoneW, py + 40, px + phoneW + 2, py + 58, 0xFF394252);

        // Outer metallic titanium-gold frame
        fillRounded(context, px, py, phoneW, phoneH, 9, FRAME_GOLD);
        // Inner dark glass bezel
        fillRounded(context, px + 1, py + 1, phoneW - 2, phoneH - 2, 8, 0xFF0C0F14);
        // Subtle top rim highlight
        context.fill(px + 9, py + 1, px + phoneW - 9, py + 2, 0x33FFFFFF);

        // Inner screen bounds
        int bezelSide = 4;
        int bezelTop = 10;
        int bezelBottom = 8;
        int sx = px + bezelSide;
        int sy = py + bezelTop;
        int sw = phoneW - bezelSide * 2;
        int sh = phoneH - bezelTop - bezelBottom;

        // Speaker slit and front camera lens on top bezel
        int speakerW = Math.max(16, phoneW / 4);
        int speakerX = px + (phoneW - speakerW) / 2;
        context.fill(speakerX, py + 4, speakerX + speakerW, py + 6, 0xFF2A313D);
        int camX = speakerX + speakerW + 5;
        context.fill(camX, py + 4, camX + 2, py + 6, ACCENT);

        // Strictly clip everything inside the phone screen
        context.enableScissor(sx, sy, sx + sw, sy + sh);
        context.fillGradient(sx, sy, sx + sw, sy + sh, 0xFF1D202E, 0xFF1E1F30);
        context.fillGradient(sx, sy + sh / 2, sx + sw, sy + sh, 0x001E3A5F, 0x33FFBB53);
        context.fillGradient(sx, sy + 18, sx + sw, sy + 56, 0x16FFFFFF, 0x00FFFFFF);

        // Status bar (compact adaptive height)
        int statusH = 11;
        renderStatusBar(context, tr, client, sx, sy, sw, statusH);

        // Reserve bottom 6px strictly for the home indicator pill
        int homeBarReserve = 6;
        int cx = sx;
        int cy = sy + statusH;
        int cw = sw;
        int ch = sh - statusH - homeBarReserve;

        float appEase = PhoneState.getAppOpenEased();
        PhoneApp renderedApp = PhoneState.getRenderedApp();

        // Home screen (slides subtly back/left as an app opens)
        if (appEase < 0.999f) {
            int homeShiftX = -Math.round(appEase * cw * 0.22f);
            renderHomeScreen(context, tr, client, cx + homeShiftX, cy, cw, ch);
        }

        // Active / transitioning app view
        if (renderedApp != null && appEase > 0.001f) {
            int appShiftY = Math.round((1.0f - appEase) * (ch + 16));
            renderAppScreen(context, tr, renderedApp, cx, cy + appShiftY, cw, ch);
        }

        // Bottom gesture indicator pill (home bar)
        int barW = Math.max(24, sw / 3);
        int barX = sx + (sw - barW) / 2;
        int barY = sy + sh - 4;
        int barColor = (renderedApp != null && appEase > 0.5f) ? 0xCCFFFFFF : 0x99FFFFFF;
        context.fill(barX, barY, barX + barW, barY + 2, barColor);

        context.disableScissor();

        // Clean up GL state
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }

    private static void renderStatusBar(DrawContext context, TextRenderer tr, MinecraftClient client,
                                        int x, int y, int w, int h) {
        context.fill(x, y, x + w, y + h, 0x55000000);

        String timeText = formatGameTime(client);
        float tScale = (w < 100) ? 0.60f : 0.68f;
        drawScaledText(context, tr, timeText, x + 4, y + (h - 8.0f * tScale) / 2.0f + 0.5f, tScale, 0xFFF1F5F9, false);

        // Battery icon (far right)
        int batW = 10;
        int batH = 5;
        int batX = x + w - batW - 5;
        int batY = y + (h - batH) / 2;
        context.fill(batX, batY, batX + batW, batY + batH, 0xCCCBD5E1);
        context.fill(batX + 1, batY + 1, batX + batW - 1, batY + batH - 1, 0xFF0F172A);
        context.fill(batX + 2, batY + 2, batX + batW - 3, batY + batH - 2, 0xFF22C55E);
        context.fill(batX + batW, batY + 1, batX + batW + 1, batY + batH - 1, 0xCCCBD5E1);

        // Signal strength bars
        int sigRight = batX - 3;
        int sigBottom = y + h - 2;
        for (int i = 0; i < 4; i++) {
            int barH = 2 + i;
            int bx = sigRight - (3 - i) * 3 - 2;
            int by = sigBottom - barH;
            context.fill(bx, by, bx + 2, sigBottom, 0xFFF8FAFC);
        }
    }

    private static void renderHomeScreen(DrawContext context, TextRenderer tr, MinecraftClient client,
                                         int x, int y, int w, int h) {
        // Strict vertical zones calculated from y and h (home indicator already excluded)
        float clockScale = Math.min(1.40f, Math.max(1.05f, h / 116.0f));
        float clockY = y + 4;
        float clockH = 8.5f * clockScale;

        String timeStr = formatGameTime(client);
        drawCenteredScaledText(context, tr, timeStr, x + w / 2.0f, clockY, clockScale, 0xFFFFFFFF, true);

        long day = (client.world != null) ? (client.world.getTimeOfDay() / 24000L) + 1 : 1;
        float subY = clockY + clockH + 2;
        float subScale = Math.min(0.60f, Math.max(0.48f, w / 160.0f));
        drawFittedCenteredText(context, tr, "iFruit • День " + day, x + w / 2.0f, subY, w - 8, subScale, 0xFF94A3B8, false);

        int divY = Math.round(subY + 8.0f * subScale + 3);
        context.fill(x + 10, divY, x + w - 10, divY + 1, 0x33FFBB53);

        // Compact 1-line footer strictly above home indicator pill
        int footerH = 10;
        int footerY = y + h - footerH;
        context.fill(x + 4, footerY - 1, x + w - 4, footerY + footerH - 1, 0x440D101A);
        drawFittedCenteredText(context, tr, "←→↑↓ · Enter · Esc", x + w / 2.0f, footerY + 1.5f, w - 10, 0.50f, 0xFFCBD5E1, false);

        // 2×2 icon grid strictly inside [gridTop .. gridBottom]
        int gridTop = divY + 4;
        int gridBottom = footerY - 3;
        int availH = Math.max(40, gridBottom - gridTop);

        PhoneApp[] apps = PhoneApp.values();
        int cols = 2;
        int rows = (apps.length + cols - 1) / cols;
        int captionGap = 2;
        float captionScale = (w < 100) ? 0.50f : 0.56f;
        int captionH = Math.max(6, Math.round(8.0f * captionScale) + 1);
        int rowGap = Math.max(3, Math.min(8, availH / 16));

        int padX = 6;
        int cellW = (w - padX * 2) / cols;
        int cellH = (availH - (rows - 1) * rowGap) / rows;
        int iconSize = Math.max(20, Math.min(38, Math.min(cellW - 8, cellH - captionH - captionGap - 3)));

        int rowStride = iconSize + captionGap + captionH + rowGap;
        int totalGridH = rows * (iconSize + captionGap + captionH) + (rows - 1) * rowGap;
        int startRowY = gridTop + Math.max(0, (availH - totalGridH) / 2);

        float pulse = 0.5f + 0.5f * (float) Math.sin(PhoneState.getTimeSeconds() * 5.0f);

        for (int i = 0; i < apps.length; i++) {
            PhoneApp app = apps[i];
            boolean selected = (i == PhoneState.getSelectedIndex());
            float scale = PhoneState.getIconScale(i);

            int col = i % cols;
            int row = i / cols;
            int cellX = x + padX + col * cellW;
            float centerX = cellX + cellW / 2.0f;
            int rowY = startRowY + row * rowStride;
            float centerY = rowY + iconSize / 2.0f;

            MatrixStack matrices = context.getMatrices();
            matrices.push();
            matrices.translate(centerX, centerY, 0.0f);
            matrices.scale(scale, scale, 1.0f);

            int half = iconSize / 2;

            if (selected) {
                int glowAlpha = Math.round(55 + pulse * 45);
                fillRounded(context, -half - 2, -half - 2, iconSize + 4, iconSize + 4, 5, (glowAlpha << 24) | 0xFFBB53);
                // Crisp thin amber-gold selection outline
                int bx0 = -half - 1;
                int by0 = -half - 1;
                int bx1 = half + 1;
                int by1 = half + 1;
                context.fill(bx0, by0, bx1, by0 + 1, ACCENT);
                context.fill(bx0, by1 - 1, bx1, by1, ACCENT);
                context.fill(bx0, by0, bx0 + 1, by1, ACCENT);
                context.fill(bx1 - 1, by0, bx1, by1, ACCENT);
            }

            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, selected ? 1.0f : 0.88f);
            context.drawTexture(
                    app.getIcon(),
                    -half, -half,
                    iconSize, iconSize,
                    0.0f, 0.0f,
                    256, 256,
                    256, 256
            );
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            matrices.pop();

            int labelColor = selected ? ACCENT_BRIGHT : 0xFFCBD5E1;
            drawFittedCenteredText(context, tr, app.getTitle(), centerX, rowY + iconSize + captionGap,
                    cellW - 2, captionScale, labelColor, true);
        }
    }

    private static void renderAppScreen(DrawContext context, TextRenderer tr, PhoneApp app,
                                        int x, int y, int w, int h) {
        if (app == PhoneApp.TELEGRAM) {
            renderTelegramApp(context, tr, x, y, w, h);
        } else {
            renderRacesApp(context, tr, x, y, w, h);
        }
    }

    private static void renderAppHeader(DrawContext context, TextRenderer tr,
                                        int x, int y, int w, int headerH,
                                        Identifier icon, String title, int accentColor,
                                        int backBgColor, int backTextColor) {
        context.fill(x, y, x + w, y + headerH, BG_HEADER);
        context.fill(x, y + headerH - 1, x + w, y + headerH, accentColor);

        int backW = (w < 100) ? 24 : 30;
        int backH = 10;
        int backX = x + 3;
        int backY = y + (headerH - 1 - backH) / 2;
        fillRounded(context, backX, backY, backW, backH, 2, backBgColor);
        String backTxt = (w < 100) ? "‹ Наз" : "‹ Назад";
        drawFittedCenteredText(context, tr, backTxt, backX + backW / 2.0f, backY + 2.5f, backW - 3, 0.50f, backTextColor, false);

        int iconSize = 10;
        int iconX = backX + backW + 3;
        int iconY = y + (headerH - 1 - iconSize) / 2;
        context.drawTexture(icon, iconX, iconY, iconSize, iconSize, 0.0f, 0.0f, 256, 256, 256, 256);

        int titleX = iconX + iconSize + 3;
        int maxTitleW = Math.max(12, (x + w - 3) - titleX);
        drawFittedLeftText(context, tr, title, titleX, y + (headerH - 1 - 5.5f) / 2.0f, maxTitleW, 0.66f, 0xFFFFFFFF, true);
    }

    private static void renderTelegramApp(DrawContext context, TextRenderer tr,
                                          int x, int y, int w, int h) {
        context.fill(x, y, x + w, y + h, 0xFF0E1621);

        int headerH = 16;
        renderAppHeader(context, tr, x, y, w, headerH,
                PhoneApp.TELEGRAM.getIcon(), "Telegram",
                0xFF2AABEE, 0x332AABEE, 0xFF7DD3FC);

        int footerH = 11;
        int footerY = y + h - footerH;
        int bodyX = x + 3;
        int bodyY = y + headerH + 3;
        int bodyW = w - 6;
        int bodyH = Math.max(10, footerY - bodyY - 3);

        fillRounded(context, bodyX, bodyY, bodyW, bodyH, 3, 0xFF17212B);

        float imgAspect = (float) TELEGRAM_IMG_W / (float) TELEGRAM_IMG_H;
        float boxAspect = (float) bodyW / (float) bodyH;

        int drawW;
        int drawH;
        if (imgAspect > boxAspect) {
            drawW = bodyW - 2;
            drawH = Math.max(1, Math.round(drawW / imgAspect));
        } else {
            drawH = bodyH - 2;
            drawW = Math.max(1, Math.round(drawH * imgAspect));
        }
        int drawX = bodyX + (bodyW - drawW) / 2;
        int drawY = bodyY + (bodyH - drawH) / 2;

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        context.drawTexture(
                TELEGRAM_IMAGE,
                drawX, drawY,
                drawW, drawH,
                0.0f, 0.0f,
                TELEGRAM_IMG_W, TELEGRAM_IMG_H,
                TELEGRAM_IMG_W, TELEGRAM_IMG_H
        );

        context.fill(x, footerY, x + w, y + h, 0xFF17212B);
        drawFittedCenteredText(context, tr, "Esc — назад", x + w / 2.0f, footerY + 2.5f, w - 8, 0.52f, 0xFF94A3B8, false);
    }

    private static void renderRacesApp(DrawContext context, TextRenderer tr,
                                       int x, int y, int w, int h) {
        context.fillGradient(x, y, x + w, y + h, 0xFF1D202E, 0xFF151624);

        int headerH = 16;
        renderAppHeader(context, tr, x, y, w, headerH,
                PhoneApp.RACES.getIcon(), "Гонки",
                ACCENT, 0x33FFBB53, ACCENT_BRIGHT);

        PhoneState.RaceMenuStep step = PhoneState.getRaceMenuStep();
        int subIdx = PhoneState.getRaceSubIndex();
        boolean inRace = RaceSessionClient.isRaceActive();
        int pendingCount = RaceLobbyData.getPendingInvites().size();

        int footerH = 11;
        int footerY = y + h - footerH;
        String toast = PhoneState.getPhoneToast();
        int bodyTop = y + headerH + 4;
        int bodyBottom = (toast != null) ? (footerY - 14) : (footerY - 3);
        int bodyH = Math.max(40, bodyBottom - bodyTop);

        int iconSize = Math.min(26, Math.max(16, bodyH / 4));
        int iconX = x + (w - iconSize) / 2;
        int iconY = bodyTop;
        context.drawTexture(
                PhoneApp.RACES.getIcon(),
                iconX, iconY,
                iconSize, iconSize,
                0.0f, 0.0f,
                256, 256,
                256, 256
        );

        int subtitleY = iconY + iconSize + 3;
        int listTop = subtitleY + 9;
        int availListH = Math.max(20, bodyBottom - listTop);

        if (!inRace && step == PhoneState.RaceMenuStep.INVITES) {
            drawFittedCenteredText(context, tr, "ПРИГЛАШЕНИЯ", x + w / 2.0f, subtitleY, w - 8, 0.56f, ACCENT_BRIGHT, true);
            var invites = RaceLobbyData.getPendingInvites();
            if (invites.isEmpty()) {
                drawFittedCenteredText(context, tr, "Нет приглашений", x + w / 2.0f, listTop + Math.max(4, availListH / 3),
                        w - 10, 0.58f, 0xFF94A3B8, false);
            } else {
                int maxShow = Math.min(3, invites.size());
                int gap = 3;
                int btnH = Math.max(18, Math.min(24, (availListH - gap * (maxShow - 1)) / maxShow));
                int btnW = w - 10;
                int btnX = x + 5;
                for (int i = 0; i < maxShow; i++) {
                    var inv = invites.get(i);
                    int by = listTop + i * (btnH + gap);
                    boolean sel = (i == subIdx);
                    fillRounded(context, btnX, by, btnW, btnH, 3, sel ? ACCENT : 0xCC1E2230);
                    int titleColor = sel ? 0xFF1A140A : 0xFFFFFFFF;
                    int subColor = sel ? 0xFF3A280A : 0xFF94A3B8;
                    drawFittedCenteredText(context, tr, inv.hostName(), x + w / 2.0f, by + 3.0f, btnW - 6, 0.60f, titleColor, !sel);
                    drawFittedCenteredText(context, tr, "Карта " + (inv.mapIndex() + 1) + " • Enter",
                            x + w / 2.0f, by + btnH - 7.5f, btnW - 6, 0.46f, subColor, false);
                }
            }
            if (toast != null) {
                int ty = footerY - 12;
                fillRounded(context, x + 4, ty, w - 8, 10, 2, 0xE6181322);
                drawFittedCenteredText(context, tr, toast, x + w / 2.0f, ty + 2.5f, w - 12, 0.48f, ACCENT_BRIGHT, false);
            }
            context.fill(x, footerY, x + w, y + h, BG_HEADER);
            drawFittedCenteredText(context, tr, "Enter · Del · Esc", x + w / 2.0f, footerY + 2.5f, w - 8, 0.50f, 0xFFCBD5E1, false);
            return;
        }

        String subtitle = inRace
                ? "АКТИВНАЯ ГОНКА"
                : ((step == PhoneState.RaceMenuStep.MAIN) ? "МЕНЮ ГОНОК" : "РЕЖИМ ЛОББИ");
        drawFittedCenteredText(context, tr, subtitle, x + w / 2.0f, subtitleY, w - 8, 0.62f, ACCENT_BRIGHT, true);

        // Order for MODE: index 0 = Обычный режим (Сервер), index 1 = Тестовый режим (15 игроков)
        String[] labels = inRace
                ? new String[]{"Выйти из гонки"}
                : ((step == PhoneState.RaceMenuStep.MAIN)
                    ? new String[]{"Собрать лобби", "Приглашение"}
                    : new String[]{"Обычный режим", "Тестовый режим"});
        String[] badges = inRace
                ? new String[]{"Вернуться назад"}
                : ((step == PhoneState.RaceMenuStep.MAIN)
                    ? new String[]{"", pendingCount > 0 ? ("Новых: " + pendingCount) : "Пусто"}
                    : new String[]{"Сервер", "15 игроков"});

        int btnW = w - 10;
        int btnX = x + 5;
        int gap = 5;
        int btnH = Math.max(19, Math.min(25, (availListH - gap * Math.max(0, labels.length - 1)) / labels.length));

        float pulse = 0.5f + 0.5f * (float) Math.sin(PhoneState.getTimeSeconds() * 5.0f);

        for (int i = 0; i < labels.length; i++) {
            int by = listTop + i * (btnH + gap);
            boolean selected = inRace || (i == subIdx);

            if (selected) {
                int glowAlpha = Math.round(55 + pulse * 45);
                fillRounded(context, btnX - 1, by - 1, btnW + 2, btnH + 2, 4, (glowAlpha << 24) | 0xFFBB53);
                fillRounded(context, btnX, by, btnW, btnH, 3, ACCENT);
                context.fill(btnX + 2, by + 1, btnX + btnW - 2, by + 2, 0x55FFFFFF);
            } else {
                fillRounded(context, btnX, by, btnW, btnH, 3, 0xCC222638);
                context.fill(btnX + 2, by + btnH - 1, btnX + btnW - 2, by + btnH, 0x33FFFFFF);
            }

            int mainColor = selected ? 0xFF1A140A : 0xFFFFFFFF;
            if (badges[i].isEmpty()) {
                drawFittedCenteredText(context, tr, labels[i], x + w / 2.0f, by + (btnH - 6.0f) / 2.0f,
                        btnW - 6, 0.64f, mainColor, !selected);
            } else {
                drawFittedCenteredText(context, tr, labels[i], x + w / 2.0f, by + 3.5f,
                        btnW - 6, 0.60f, mainColor, !selected);
                int tagColor = selected ? 0xFF3E2908 : 0xFF94A3B8;
                drawFittedCenteredText(context, tr, badges[i], x + w / 2.0f, by + btnH - 7.5f,
                        btnW - 6, 0.48f, tagColor, false);
            }
        }

        if (toast != null) {
            int ty = footerY - 12;
            fillRounded(context, x + 4, ty, w - 8, 10, 2, 0xE6181322);
            drawFittedCenteredText(context, tr, toast, x + w / 2.0f, ty + 2.5f, w - 12, 0.48f, ACCENT_BRIGHT, false);
        }

        context.fill(x, footerY, x + w, y + h, BG_HEADER);
        drawFittedCenteredText(context, tr, "↑↓ · Enter · Esc", x + w / 2.0f, footerY + 2.5f, w - 8, 0.50f, 0xFFCBD5E1, false);
    }

    private static String formatGameTime(MinecraftClient client) {
        if (client.world == null) {
            return "12:00";
        }
        long ticks = client.world.getTimeOfDay() % 24000L;
        if (ticks < 0) {
            ticks += 24000L;
        }
        int totalMinutes = (int) ((ticks * 1440L) / 24000L);
        int hours = (totalMinutes / 60 + 6) % 24;
        int minutes = totalMinutes % 60;
        return String.format("%02d:%02d", hours, minutes);
    }

    static void drawScaledText(DrawContext context, TextRenderer tr, String text,
                               float x, float y, float scale, int color, boolean shadow) {
        MatrixStack m = context.getMatrices();
        m.push();
        m.translate(x, y, 0.0f);
        m.scale(scale, scale, 1.0f);
        context.drawText(tr, text, 0, 0, color, shadow);
        m.pop();
    }

    static void drawCenteredScaledText(DrawContext context, TextRenderer tr, String text,
                                       float centerX, float y, float scale, int color, boolean shadow) {
        MatrixStack m = context.getMatrices();
        m.push();
        m.translate(centerX, y, 0.0f);
        m.scale(scale, scale, 1.0f);
        int tw = tr.getWidth(text);
        context.drawText(tr, text, -tw / 2, 0, color, shadow);
        m.pop();
    }

    static void drawFittedCenteredText(DrawContext context, TextRenderer tr, String text,
                                       float centerX, float y, int maxWidth, float maxScale,
                                       int color, boolean shadow) {
        if (text == null || text.isEmpty() || maxWidth <= 2) {
            return;
        }
        int rawW = tr.getWidth(text);
        float scale = maxScale;
        if (rawW * scale > maxWidth) {
            scale = (float) maxWidth / (float) rawW;
        }
        String draw = text;
        if (scale < 0.42f) {
            scale = 0.42f;
            int maxRaw = Math.max(4, Math.floorDiv((int) (maxWidth / scale), 1));
            draw = trimWithEllipsis(tr, text, maxRaw);
        }
        drawCenteredScaledText(context, tr, draw, centerX, y, scale, color, shadow);
    }

    static void drawFittedLeftText(DrawContext context, TextRenderer tr, String text,
                                   float x, float y, int maxWidth, float maxScale,
                                   int color, boolean shadow) {
        if (text == null || text.isEmpty() || maxWidth <= 2) {
            return;
        }
        int rawW = tr.getWidth(text);
        float scale = maxScale;
        if (rawW * scale > maxWidth) {
            scale = (float) maxWidth / (float) rawW;
        }
        String draw = text;
        if (scale < 0.42f) {
            scale = 0.42f;
            int maxRaw = Math.max(4, Math.floorDiv((int) (maxWidth / scale), 1));
            draw = trimWithEllipsis(tr, text, maxRaw);
        }
        drawScaledText(context, tr, draw, x, y, scale, color, shadow);
    }

    private static String trimWithEllipsis(TextRenderer tr, String text, int maxRawWidth) {
        if (tr.getWidth(text) <= maxRawWidth) {
            return text;
        }
        int ellW = tr.getWidth("…");
        String trimmed = tr.trimToWidth(text, Math.max(1, maxRawWidth - ellW));
        return trimmed + "…";
    }

    static void fillRounded(DrawContext context, int x, int y, int w, int h, int radius, int color) {
        int r = Math.min(radius, Math.min(w, h) / 2);
        if (r <= 0) {
            context.fill(x, y, x + w, y + h, color);
            return;
        }
        context.fill(x + r, y, x + w - r, y + h, color);
        context.fill(x, y + r, x + r, y + h - r, color);
        context.fill(x + w - r, y + r, x + w, y + h - r, color);

        for (int dy = 0; dy < r; dy++) {
            float ny = (r - dy - 0.5f) / r;
            int dx = (int) Math.round(r - Math.sqrt(Math.max(0.0f, 1.0f - ny * ny)) * r);
            context.fill(x + dx, y + dy, x + r, y + dy + 1, color);
            context.fill(x + w - r, y + dy, x + w - dx, y + dy + 1, color);
            context.fill(x + dx, y + h - dy - 1, x + r, y + h - dy, color);
            context.fill(x + w - r, y + h - dy - 1, x + w - dx, y + h - dy, color);
        }
    }
}
