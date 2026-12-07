package org.example;

import java.util.function.Consumer;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;

// $FF: synthetic class
final class Main$5 implements Consumer {
   final Main plugin;
   final Item casing;

   public Main$5(Main var1, Item var2) {
      this.plugin = var1;
      this.casing = var2;
   }

   public void accept(Object var1) {
      ((Player)var1).hideEntity(this.plugin, this.casing);
   }
}
