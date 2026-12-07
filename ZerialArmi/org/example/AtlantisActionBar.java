package org.example;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

final class AtlantisActionBar {
   private static final Key BAR_FONT = Key.key("atlantis", "armi");
   private static final Key SPACE_FONT = Key.key("mythichud", "spaces");
   private static final Key MAGAZINE_FONT = Key.key("minecraft", "caricatore");
   private static final Key DEFAULT_FONT = Key.key("minecraft", "default");
   private static final char[] CENTER_GLYPHS = new char[]{'\ue001', '\ue002', '\ue003', '\ue004', '\ue005', '\ue006', '\ue007', '\ue008', '\ue009'};

   private AtlantisActionBar() {
   }

   static Component taser(int charges, int capacity) {
      Component value = Component.text(charges + "/" + capacity, NamedTextColor.WHITE);
      return magazinePanel().append(Component.text("Caricatore » ", NamedTextColor.GRAY).font(DEFAULT_FONT)).append(value.font(DEFAULT_FONT));
   }

   static Component taserNotice(String message, NamedTextColor color) {
      return magazinePanel().append(space("Nessun dardo".equals(message) ? 12 : -8)).append(Component.text(message, color).font(DEFAULT_FONT));
   }

   static Component notice(String message, NamedTextColor color) {
      int textWidth = message.length() * 5;
      int margin = Math.max(0, (230 - textWidth) / 2);
      Component background = Component.text(drawBackground(230), NamedTextColor.WHITE).font(BAR_FONT);
      return ((TextComponent)((TextComponent)((TextComponent)Component.empty().append(background)).append(space(-(230 - margin)))).append(Component.text(message, color))).append(space(230 - margin - textWidth));
   }

   static Component progressBar(double progress) {
      return buildProgressBar(progress, 230, 20);
   }

   static Component smallProgressBar(double progress) {
      return buildProgressBar(progress, 160, 14);
   }

   private static Component buildProgressBar(double progress, int panelWidth, int segments) {
      double clamped = Math.max(0.0D, Math.min(1.0D, progress));
      int filled = (int)Math.round(clamped * (double)segments);
      int empty = segments - filled;
      int barPixelWidth = segments * 6;
      int margin = Math.max(0, (panelWidth - barPixelWidth) / 2);
      Component background = Component.text(drawBackground(panelWidth), NamedTextColor.WHITE).font(BAR_FONT);
      Component bar = Component.empty().append(Component.text("█".repeat(filled), NamedTextColor.GREEN).font(DEFAULT_FONT)).append(Component.text("█".repeat(empty), NamedTextColor.DARK_GRAY).font(DEFAULT_FONT));
      return Component.empty().append(background).append(space(-(panelWidth - margin))).append(bar).append(space(panelWidth - margin - barPixelWidth));
   }

   private static String drawBackground(int width) {
      StringBuilder builder = (new StringBuilder()).append('\ue000').append('\ue00b');
      int center = width - 10;

      for(int i = CENTER_GLYPHS.length - 1; i >= 0; --i) {
         if ((center & 1 << i) != 0) {
            builder.append(CENTER_GLYPHS[i]).append('\ue00b');
         }
      }

      return builder.append('\ue00a').append('\ue00b').toString();
   }

   private static Component magazinePanel() {
      return Component.text("\ue900\ue901", NamedTextColor.WHITE).font(MAGAZINE_FONT).decoration(TextDecoration.ITALIC, false);
   }

   private static Component space(int width) {
      if (width == 0) {
         return Component.empty();
      } else {
         char glyph = (char)((width > 0 ? '\ue000' : '\uf000') + Math.abs(width));
         return Component.text(String.valueOf(glyph)).font(SPACE_FONT);
      }
   }
}
