package com.craftive.fronchrismas;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarFlag;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.ServicesManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.EulerAngle;
import org.bukkit.util.Vector;

public class FronChrismasPlugin extends JavaPlugin implements Listener {
   private Object economy;
   private final Random random = new Random();
   private final Set<UUID> giftEntities = new HashSet();
   private final Set<UUID> displayEntities = new HashSet();
   private final Map<UUID, Long> pickedUp = new HashMap();
   private final List<GiftData> activeGifts = new ArrayList();
   private SantaRunnable santaTask;
   private BukkitTask timerTask;
   private BukkitRunnable giftTicker;
   private boolean eventActive = false;
   private boolean eventRunning = false;
   private int remainingSeconds = 0;
   private int totalSeconds = 0;
   private int eventDurationSeconds = 180;
   private int secondTickCounter = 0;
   private NamespacedKey giftKey;
   private NamespacedKey displayKey;
   private BossBar eventBossBar;

   public void onEnable() {
      this.saveDefaultConfig();
      this.giftKey = new NamespacedKey(this, "gift_id");
      this.displayKey = new NamespacedKey(this, "display_id");
      if (!this.setupEconomy()) {
         this.getLogger().warning("Vault economy not found! Money rewards will not be given.");
      }

      if (this.getCommand("fronchrismas") != null) {
         this.getCommand("fronchrismas").setExecutor(new FronChrismasCommand());
      }

      Bukkit.getPluginManager().registerEvents(this, this);
      this.giftTicker = new BukkitRunnable() {
         public void run() {
            if (FronChrismasPlugin.this.eventActive) {
               ++FronChrismasPlugin.this.secondTickCounter;
               if (FronChrismasPlugin.this.secondTickCounter >= 20) {
                  FronChrismasPlugin.this.secondTickCounter = 0;
                  FronChrismasPlugin.this.tickSecond();
               }

               if (FronChrismasPlugin.this.eventRunning) {
                  FronChrismasPlugin.this.tickGifts();
               }

            }
         }
      };
      this.giftTicker.runTaskTimer(this, 0L, 1L);
      this.getLogger().info("FronChrismas v1.6 enabled! Use /chrismas start");
   }

   public void onDisable() {
      this.stopEvent(false);
      if (this.giftTicker != null) {
         this.giftTicker.cancel();
         this.giftTicker = null;
      }

      if (this.eventBossBar != null) {
         this.eventBossBar.removeAll();
         this.eventBossBar = null;
      }

   }

   private boolean setupEconomy() {
      if (this.getServer().getPluginManager().getPlugin("Vault") == null) {
         return false;
      } else {
         try {
            Class var1 = Class.forName("net.milkbowl.vault.economy.Economy");
            ServicesManager var2 = this.getServer().getServicesManager();
            Object var3 = var2.getClass().getMethod("getRegistration", Class.class).invoke(var2, var1);
            if (var3 == null) {
               return false;
            } else {
               this.economy = var3.getClass().getMethod("getProvider").invoke(var3);
               return this.economy != null;
            }
         } catch (Throwable var4) {
            return false;
         }
      }
   }

   private void startEvent(int var1, int var2) {
      if (var1 < 5) {
         var1 = 5;
      }

      if (var2 < 10) {
         var2 = 10;
      }

      if (this.eventActive) {
         this.stopEvent(false);
      }

      this.eventActive = true;
      this.eventRunning = false;
      this.totalSeconds = var1;
      this.remainingSeconds = var1;
      this.eventDurationSeconds = var2;
      this.secondTickCounter = 0;
      this.getLogger().info("Countdown started: " + var1 + " sec until event, then event for " + var2 + " sec");
      World var3 = this.getSpawnWorld();
      if (var3 == null) {
         this.getLogger().warning("Spawn world not found!");
         this.eventActive = false;
      } else {
         if (this.eventBossBar != null) {
            this.eventBossBar.removeAll();
            this.eventBossBar = null;
         }

         if (this.santaTask != null) {
            try {
               this.santaTask.cancel();
            } catch (Throwable var7) {
            }

            this.santaTask = null;
         }

         if (this.timerTask != null) {
            try {
               this.timerTask.cancel();
            } catch (Throwable var6) {
            }

            this.timerTask = null;
         }

         this.eventBossBar = Bukkit.createBossBar(this.buildBossBarTitle(this.remainingSeconds), BarColor.YELLOW, BarStyle.SOLID, new BarFlag[0]);
         this.eventBossBar.setProgress((double)1.0F);
         this.eventBossBar.setVisible(true);

         for(Player var5 : Bukkit.getOnlinePlayers()) {
            this.eventBossBar.addPlayer(var5);
            var5.sendMessage(this.colorize("&6\ud83c\udf84 &fНовогоднее событие начнётся через &e" + var1 + " &fсек! &6\ud83c\udf84"));
            var5.playSound(var5.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0F, 1.0F);
         }

         this.updateBossBar();
      }
   }

   private void beginActualEvent() {
      this.eventRunning = true;
      this.totalSeconds = this.eventDurationSeconds;
      this.remainingSeconds = this.eventDurationSeconds;
      this.secondTickCounter = 0;
      this.getLogger().info("EVENT STARTED! Running for " + this.eventDurationSeconds + " seconds");

      for(Player var2 : Bukkit.getOnlinePlayers()) {
         var2.sendMessage(this.colorize(this.getConfig().getString("messages.event-start", "&6\ud83c\udf84 &fНовогоднее событие началось! &6\ud83c\udf84")));
         var2.playSound(var2.getLocation(), Sound.BLOCK_BELL_USE, 1.0F, 1.0F);
         var2.playSound(var2.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.0F, 1.0F);
      }

      try {
         this.santaTask = new SantaRunnable();
         this.santaTask.runTaskTimer(this, 0L, 2L);
      } catch (Throwable var3) {
         this.getLogger().severe("Failed to spawn Santa: " + var3.getMessage());
         var3.printStackTrace();
      }

      if (this.eventBossBar != null) {
         this.eventBossBar.setColor(BarColor.RED);
      }

      this.updateBossBar();
   }

   private void tickSecond() {
      if (this.eventActive) {
         --this.remainingSeconds;
         Logger var10000 = this.getLogger();
         String var10001 = this.eventRunning ? "RUNNING" : "COUNTDOWN";
         var10000.info("[Timer] phase=" + var10001 + " remaining=" + this.remainingSeconds);
         if (this.remainingSeconds <= 0) {
            if (!this.eventRunning) {
               this.beginActualEvent();
            } else {
               this.getLogger().info("[Timer] event time up, stopping");
               if (this.santaTask != null) {
                  try {
                     this.santaTask.despawn();
                  } catch (Throwable var2) {
                  }
               }

               this.stopEvent(true);
            }
         } else {
            this.updateBossBar();
         }
      }
   }

   private void updateBossBar() {
      if (this.eventBossBar != null) {
         String var1 = this.buildBossBarTitle(this.remainingSeconds);
         double var2 = this.totalSeconds > 0 ? Math.max((double)0.0F, Math.min((double)1.0F, (double)this.remainingSeconds / (double)this.totalSeconds)) : (double)0.0F;

         try {
            this.eventBossBar.setTitle(var1);
            this.eventBossBar.setProgress(var2);
            if (this.remainingSeconds <= 10) {
               this.eventBossBar.setColor(BarColor.RED);
            } else if (this.remainingSeconds <= 30) {
               this.eventBossBar.setColor(BarColor.YELLOW);
            } else {
               this.eventBossBar.setColor(BarColor.GREEN);
            }
         } catch (Throwable var11) {
            this.getLogger().warning("BossBar update failed: " + var11.getMessage());
         }

         for(Player var5 : Bukkit.getOnlinePlayers()) {
            try {
               if (!this.eventBossBar.getPlayers().contains(var5)) {
                  this.eventBossBar.addPlayer(var5);
               }
            } catch (Throwable var10) {
            }

            try {
               var5.sendActionBar(LegacyComponentSerializer.legacyAmpersand().deserialize(var1));
            } catch (Throwable var9) {
               try {
                  var5.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(ChatColor.translateAlternateColorCodes('&', var1)));
               } catch (Throwable var8) {
               }
            }
         }

      }
   }

   private void stopEvent(boolean var1) {
      if (this.eventActive) {
         this.eventActive = false;
         this.eventRunning = false;
         this.secondTickCounter = 0;
         if (this.santaTask != null) {
            this.santaTask.despawn();
            this.santaTask.cancel();
            this.santaTask = null;
         }

         if (this.timerTask != null) {
            this.timerTask.cancel();
            this.timerTask = null;
         }

         if (this.eventBossBar != null) {
            this.eventBossBar.removeAll();
            this.eventBossBar.setVisible(false);
            this.eventBossBar = null;
         }

         for(GiftData var4 : new ArrayList(this.activeGifts)) {
            this.removeGift(var4);
         }

         this.activeGifts.clear();

         for(UUID var9 : new ArrayList(this.giftEntities)) {
            Entity var2 = Bukkit.getEntity(var9);
            if (var2 != null) {
               var2.remove();
            }
         }

         this.giftEntities.clear();

         for(UUID var10 : new ArrayList(this.displayEntities)) {
            Entity var5 = Bukkit.getEntity(var10);
            if (var5 != null) {
               var5.remove();
            }
         }

         this.displayEntities.clear();
         if (var1) {
            for(Player var11 : Bukkit.getOnlinePlayers()) {
               var11.sendMessage(ChatColor.translateAlternateColorCodes('&', this.getConfig().getString("messages.event-end", "&6\ud83c\udf84 &fНовогоднее событие завершено! &6\ud83c\udf84")));
            }
         }

      }
   }

   private String formatTime(long var1) {
      return String.format("%02d:%02d", var1 / 60L, var1 % 60L);
   }

   private String colorize(String var1) {
      return var1 == null ? "" : ChatColor.translateAlternateColorCodes('&', var1);
   }

   private String buildBossBarTitle(int var1) {
      String var2;
      if (!this.eventRunning) {
         var2 = this.getConfig().getString("messages.bossbar-countdown", (String)null);
         if (var2 == null || var2.isEmpty() || !this.containsCyrillic(var2)) {
            var2 = "&eНовогоднее событие! До начала: &6%time%";
         }
      } else {
         var2 = this.getConfig().getString("messages.bossbar-running", (String)null);
         if (var2 == null || var2.isEmpty() || !this.containsCyrillic(var2)) {
            var2 = "&aСобытие идёт! До конца: &6%time%";
         }
      }

      return this.colorize(var2.replace("%time%", String.valueOf(var1)));
   }

   private boolean containsCyrillic(String var1) {
      for(int var2 = 0; var2 < var1.length(); ++var2) {
         char var3 = var1.charAt(var2);
         if (var3 >= 1024 && var3 <= 1279) {
            return true;
         }
      }

      return false;
   }

   private World getSpawnWorld() {
      String var1 = this.getConfig().getString("event.world", "world");
      World var2 = Bukkit.getWorld(var1);
      if (var2 == null && !Bukkit.getWorlds().isEmpty()) {
         var2 = (World)Bukkit.getWorlds().get(0);
      }

      return var2;
   }

   private Location getCenter() {
      World var1 = this.getSpawnWorld();
      double var2 = this.getConfig().getDouble("event.center.x", (double)0.0F);
      double var4 = this.getConfig().getDouble("event.center.y", (double)100.0F);
      double var6 = this.getConfig().getDouble("event.center.z", (double)0.0F);
      return new Location(var1, var2, var4, var6);
   }

   private void dropGift(Location var1) {
      if (var1 != null && var1.getWorld() != null) {
         double var4 = this.getConfig().getDouble("gifts.drop-radius", (double)20.0F);
         double var6 = (this.random.nextDouble() - (double)0.5F) * (double)2.0F * var4;
         double var8 = (this.random.nextDouble() - (double)0.5F) * (double)2.0F * var4;
         Location var10 = var1.clone().add(var6, (double)0.0F, var8);
         World var11 = var10.getWorld();
         int var12 = var11.getHighestBlockYAt(var10);
         var10.setY((double)var12 + (double)1.0F);
         GiftReward var13 = this.pickReward();
         if (var13 != null) {
            Material var14 = Material.matchMaterial(var13.material);
            if (var14 == null) {
               var14 = Material.RED_CONCRETE;
            }

            ItemStack var2;
            ItemMeta var3;
            if ((var3 = (var2 = new ItemStack(var14)).getItemMeta()) != null) {
               var3.setDisplayName(ChatColor.translateAlternateColorCodes('&', var13.displayName));
               var3.getPersistentDataContainer().set(this.giftKey, PersistentDataType.STRING, var13.id);
               var2.setItemMeta(var3);
            }

            Item var15 = var11.dropItem(var1.clone(), var2);
            Vector var16 = var10.toVector().subtract(var1.toVector());
            double var17 = Math.max((double)1.0F, var16.length());
            Vector var19 = var16.normalize().multiply(Math.min(1.2, var17 * 0.08));
            var19.setY(0.35 + this.random.nextDouble() * (double)0.25F);
            var15.setVelocity(var19);
            var15.setPickupDelay(32767);
            var15.setGlowing(true);
            var15.setCustomName(ChatColor.translateAlternateColorCodes('&', var13.displayName));
            var15.setCustomNameVisible(true);
            var15.getPersistentDataContainer().set(this.giftKey, PersistentDataType.STRING, var13.id);
            this.giftEntities.add(var15.getUniqueId());
            var11.spawnParticle(Particle.CRIT, var1, 20, 0.3, 0.3, 0.3, 0.1);
            var11.spawnParticle(Particle.SNOWFLAKE, var1, 30, (double)0.5F, (double)0.5F, (double)0.5F, 0.05);
            var11.playSound(var1, Sound.ENTITY_SNOWBALL_THROW, 1.2F, 0.8F);
            TextDisplay var20 = (TextDisplay)var11.spawn(var1.clone().add((double)0.0F, 1.2, (double)0.0F), TextDisplay.class, (var2x) -> {
               var2x.setText(ChatColor.translateAlternateColorCodes('&', var13.displayName));
               var2x.setBillboard(Billboard.CENTER);
               var2x.setSeeThrough(true);
               var2x.setShadowed(true);
               var2x.setBackgroundColor(Color.fromARGB(140, 0, 0, 0));
               var2x.setViewRange(64.0F);
               var2x.setPersistent(false);
               var2x.getPersistentDataContainer().set(this.displayKey, PersistentDataType.STRING, var13.id);
            });
            this.displayEntities.add(var20.getUniqueId());
            this.activeGifts.add(new GiftData(var15, var20, var13, var10));
         }
      }
   }

   private GiftReward pickReward() {
      List var1 = this.getConfig().getMapList("rewards");
      if (var1.isEmpty()) {
         return null;
      } else {
         double var2 = (double)0.0F;

         for(Object var5 : var1) {
            Map var6 = (Map)var5;
            Object var7 = var6.get("chance");
            if (var7 instanceof Number) {
               var2 += ((Number)var7).doubleValue();
            }
         }

         if (var2 <= (double)0.0F) {
            return null;
         } else {
            double var13 = this.random.nextDouble() * var2;
            double var14 = (double)0.0F;

            for(Object var9 : var1) {
               Map var10 = (Map)var9;
               Object var11 = var10.get("chance");
               if (var11 instanceof Number && var13 <= (var14 += ((Number)var11).doubleValue())) {
                  GiftReward var12 = new GiftReward();
                  var12.id = String.valueOf(var10.get("id"));
                  var12.displayName = String.valueOf(var10.get("display-name"));
                  var12.material = String.valueOf(var10.get("material"));
                  var12.type = String.valueOf(var10.get("type"));
                  var12.amount = var10.get("amount") instanceof Number ? ((Number)var10.get("amount")).intValue() : 0;
                  var12.command = var10.get("command") != null ? String.valueOf(var10.get("command")) : null;
                  return var12;
               }
            }

            return null;
         }
      }
   }

   private void giveReward(Player var1, GiftReward var2) {
      Location var3 = var1.getLocation();
      var3.getWorld().spawnParticle(Particle.FIREWORK, var3.clone().add((double)0.0F, (double)1.0F, (double)0.0F), 40, (double)0.5F, (double)0.5F, (double)0.5F, 0.15);
      var3.getWorld().playSound(var3, Sound.ENTITY_PLAYER_LEVELUP, 1.0F, 1.5F);
      var3.getWorld().playSound(var3, Sound.BLOCK_NOTE_BLOCK_BELL, 1.0F, 2.0F);
      var1.sendMessage(ChatColor.translateAlternateColorCodes('&', this.getConfig().getString("messages.gift-picked", "&6\ud83c\udf84 &fВы подобрали подарок!")));
      var1.sendMessage(ChatColor.translateAlternateColorCodes('&', "&aНаграда: " + var2.displayName));
      if ("money".equalsIgnoreCase(var2.type)) {
         if (this.economy != null) {
            try {
               this.economy.getClass().getMethod("depositPlayer", OfflinePlayer.class, Double.TYPE).invoke(this.economy, var1, var2.amount);
            } catch (Throwable var5) {
               var1.sendMessage(String.valueOf(ChatColor.RED) + "Экономика недоступна!");
            }
         } else {
            var1.sendMessage(String.valueOf(ChatColor.RED) + "Экономика недоступна!");
         }
      } else if ("command".equalsIgnoreCase(var2.type) && var2.command != null) {
         String var4 = var2.command.replace("%player%", var1.getName());
         Bukkit.dispatchCommand(Bukkit.getConsoleSender(), var4);
      }

   }

   private void removeGift(GiftData var1) {
      if (var1.item != null && var1.item.isValid()) {
         this.giftEntities.remove(var1.item.getUniqueId());
         var1.item.remove();
      }

      if (var1.display != null && var1.display.isValid()) {
         this.displayEntities.remove(var1.display.getUniqueId());
         var1.display.remove();
      }

      this.activeGifts.remove(var1);
   }

   private void tickGifts() {
      for(GiftData var2 : new ArrayList(this.activeGifts)) {
         if (var2.item != null && var2.item.isValid()) {
            ++var2.ticks;
            Location var3 = var2.item.getLocation();
            if (var2.display != null && var2.display.isValid()) {
               var2.display.teleport(var3.clone().add((double)0.0F, 1.2, (double)0.0F));
            }

            if (!var2.landed) {
               if (!var2.item.isOnGround() && var2.ticks <= 100) {
                  if (var2.ticks % 3 == 0) {
                     var3.getWorld().spawnParticle(Particle.SNOWFLAKE, var3, 3, 0.3, 0.3, 0.3, 0.02);
                  }
               } else {
                  var2.landed = true;
                  var2.item.setVelocity(new Vector(0, 0, 0));
                  var2.item.setGravity(false);
                  var3.getWorld().spawnParticle(Particle.FIREWORK, var3, 30, (double)0.5F, (double)0.5F, (double)0.5F, 0.1);
                  var3.getWorld().playSound(var3, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0F, 1.5F);
               }
            } else {
               if (var2.ticks % 10 == 0) {
                  var3.getWorld().spawnParticle(Particle.END_ROD, var3.clone().add((double)0.0F, (double)0.5F, (double)0.0F), 2, 0.3, 0.3, 0.3, 0.01);
               }

               for(Player var5 : var3.getWorld().getPlayers()) {
                  Long var6;
                  if (!(var5.getLocation().distanceSquared(var3) > (double)2.25F) && ((var6 = (Long)this.pickedUp.get(var5.getUniqueId())) == null || System.currentTimeMillis() - var6 >= 2000L)) {
                     this.pickedUp.put(var5.getUniqueId(), System.currentTimeMillis());
                     this.giveReward(var5, var2.reward);
                     this.removeGift(var2);
                     break;
                  }
               }
            }
         } else {
            this.removeGift(var2);
         }
      }

   }

   @EventHandler
   public void onCombust(EntityCombustEvent var1) {
      if (this.giftEntities.contains(var1.getEntity().getUniqueId()) || this.displayEntities.contains(var1.getEntity().getUniqueId())) {
         var1.setCancelled(true);
      }

   }

   @EventHandler
   public void onJoin(PlayerJoinEvent var1) {
      if (this.eventActive && this.eventBossBar != null) {
         this.eventBossBar.addPlayer(var1.getPlayer());
      }

   }

   @EventHandler
   public void onQuit(PlayerQuitEvent var1) {
      this.pickedUp.remove(var1.getPlayer().getUniqueId());
      if (this.eventBossBar != null) {
         this.eventBossBar.removePlayer(var1.getPlayer());
      }

   }

   class FronChrismasCommand implements CommandExecutor {
      public boolean onCommand(CommandSender var1, Command var2, String var3, String[] var4) {
         if (!var1.hasPermission("fronchrismas.admin")) {
            var1.sendMessage(String.valueOf(ChatColor.RED) + "У вас нет прав!");
            return true;
         } else if (var4.length == 0) {
            int var11 = FronChrismasPlugin.this.getConfig().getInt("event.countdown-seconds", 60);
            int var13 = FronChrismasPlugin.this.getConfig().getInt("event.duration-seconds", 180);
            var1.sendMessage(String.valueOf(ChatColor.GOLD) + "===== FronChrismas =====");
            String var18 = String.valueOf(ChatColor.YELLOW);
            var1.sendMessage(var18 + "/" + var3 + " start [до_начала] [длительность]");
            var1.sendMessage(String.valueOf(ChatColor.GRAY) + "   1) отсчёт до начала события");
            var1.sendMessage(String.valueOf(ChatColor.GRAY) + "   2) сколько длится само событие");
            var18 = String.valueOf(ChatColor.GRAY);
            var1.sendMessage(var18 + "   пример: /" + var3 + " start 30 180");
            var1.sendMessage(String.valueOf(ChatColor.GRAY) + "   (через 30 сек старт, ивент 180 сек)");
            var1.sendMessage(String.valueOf(ChatColor.GRAY) + "   по умолчанию: " + var11 + " / " + var13);
            var18 = String.valueOf(ChatColor.YELLOW);
            var1.sendMessage(var18 + "/" + var3 + " stop" + String.valueOf(ChatColor.GRAY) + " — остановить");
            var18 = String.valueOf(ChatColor.YELLOW);
            var1.sendMessage(var18 + "/" + var3 + " tp" + String.valueOf(ChatColor.GRAY) + " — тп к Деду Морозу");
            var18 = String.valueOf(ChatColor.YELLOW);
            var1.sendMessage(var18 + "/" + var3 + " reload" + String.valueOf(ChatColor.GRAY) + " — перезагрузить конфиг");
            if (FronChrismasPlugin.this.eventActive) {
               if (!FronChrismasPlugin.this.eventRunning) {
                  var18 = String.valueOf(ChatColor.YELLOW);
                  var1.sendMessage(var18 + "Отсчёт до начала: " + FronChrismasPlugin.this.remainingSeconds + " сек");
               } else {
                  var18 = String.valueOf(ChatColor.GREEN);
                  var1.sendMessage(var18 + "Ивент идёт, осталось: " + FronChrismasPlugin.this.remainingSeconds + " сек");
               }
            }

            return true;
         } else if (var4[0].equalsIgnoreCase("start")) {
            if (FronChrismasPlugin.this.eventActive) {
               var1.sendMessage(String.valueOf(ChatColor.RED) + "Уже запущено! Осталось: " + FronChrismasPlugin.this.remainingSeconds + " сек. Сначала /" + var3 + " stop");
               return true;
            } else {
               int var10 = FronChrismasPlugin.this.getConfig().getInt("event.countdown-seconds", 60);
               int var12 = FronChrismasPlugin.this.getConfig().getInt("event.duration-seconds", 180);
               if (var4.length >= 2) {
                  try {
                     var10 = Integer.parseInt(var4[1]);
                  } catch (NumberFormatException var9) {
                     String var16 = String.valueOf(ChatColor.RED);
                     var1.sendMessage(var16 + "Неверное число: " + var4[1]);
                     return true;
                  }
               }

               if (var4.length >= 3) {
                  try {
                     var12 = Integer.parseInt(var4[2]);
                  } catch (NumberFormatException var8) {
                     String var17 = String.valueOf(ChatColor.RED);
                     var1.sendMessage(var17 + "Неверное число: " + var4[2]);
                     return true;
                  }
               }

               if (var10 < 5) {
                  var1.sendMessage(String.valueOf(ChatColor.RED) + "Отсчёт минимум 5 секунд!");
                  return true;
               } else if (var12 < 10) {
                  var1.sendMessage(String.valueOf(ChatColor.RED) + "Длительность ивента минимум 10 секунд!");
                  return true;
               } else {
                  FronChrismasPlugin.this.startEvent(var10, var12);
                  var1.sendMessage(String.valueOf(ChatColor.GREEN) + "\ud83c\udf84 Отсчёт " + var10 + " сек, затем ивент " + var12 + " сек");
                  return true;
               }
            }
         } else if (var4[0].equalsIgnoreCase("stop")) {
            if (!FronChrismasPlugin.this.eventActive) {
               var1.sendMessage(String.valueOf(ChatColor.RED) + "Событие не запущено!");
               return true;
            } else {
               FronChrismasPlugin.this.stopEvent(true);
               var1.sendMessage(String.valueOf(ChatColor.GREEN) + "Событие остановлено.");
               return true;
            }
         } else if (var4[0].equalsIgnoreCase("reload")) {
            FronChrismasPlugin.this.reloadConfig();
            var1.sendMessage(String.valueOf(ChatColor.GREEN) + "Конфигурация перезагружена.");
            return true;
         } else if (!var4[0].equalsIgnoreCase("tp") && !var4[0].equalsIgnoreCase("tpto") && !var4[0].equalsIgnoreCase("to")) {
            String var15 = String.valueOf(ChatColor.RED);
            var1.sendMessage(var15 + "Неизвестная команда. Напиши /" + var3 + " для списка.");
            return true;
         } else if (!(var1 instanceof Player)) {
            var1.sendMessage(String.valueOf(ChatColor.RED) + "Только для игроков!");
            return true;
         } else {
            Player var6 = (Player)var1;
            if (!FronChrismasPlugin.this.eventActive) {
               String var14 = String.valueOf(ChatColor.RED);
               var1.sendMessage(var14 + "Событие не запущено. Напиши /" + var3 + " start");
               return true;
            } else if (!FronChrismasPlugin.this.eventRunning) {
               var6.teleport(FronChrismasPlugin.this.getCenter().clone().add((double)0.5F, (double)1.0F, (double)0.5F));
               String var10001 = String.valueOf(ChatColor.YELLOW);
               var6.sendMessage(var10001 + "Ещё отсчёт до начала: " + FronChrismasPlugin.this.remainingSeconds + " сек.");
               var6.sendMessage(String.valueOf(ChatColor.GRAY) + "Дед Мороз появится, когда отсчёт дойдёт до 0.");
               var6.playSound(var6.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.0F);
               return true;
            } else {
               Location var5;
               if (FronChrismasPlugin.this.santaTask != null && (var5 = FronChrismasPlugin.this.santaTask.getSantaLocation()) != null) {
                  var6.teleport(var5.clone().add((double)0.0F, (double)-2.0F, (double)0.0F));
                  var6.sendMessage(String.valueOf(ChatColor.GREEN) + "\ud83c\udf84 Телепорт к Деду Морозу!");
                  var6.playSound(var6.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.0F);
                  return true;
               } else {
                  var6.teleport(FronChrismasPlugin.this.getCenter().clone().add((double)0.5F, (double)1.0F, (double)0.5F));
                  var6.sendMessage(String.valueOf(ChatColor.YELLOW) + "Дед Мороз не найден, телепорт в центр события.");
                  var6.playSound(var6.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.0F);
                  return true;
               }
            }
         }
      }
   }

   class SantaRunnable extends BukkitRunnable {
      private double angle = (double)0.0F;
      private ArmorStand santa;
      private Boat sleigh;
      private int tick = 0;
      private int giftCooldown = 0;
      private final int minInterval = Math.max(20, FronChrismasPlugin      private ArmorStand santa;
      private Boat sleigh;
      private int tick = 0;
      private int giftCooldown = 0;
      private final int minInterval = Math.max(20, FronChrismasPlugin.this.getConfig().getInt("gifts.min-interval-ticks", 40));
      private final int maxInterval;

      SantaRunnable() {
         this.maxInterval = Math.max(this.minInterval, FronChrismasPlugin.this.getConfig().getInt("gifts.max-interval-ticks", 80));
         this.spawnSanta();
         this.giftCooldown = 10;
      }

      private ItemStack coloredLeather(Material var1, int var2, int var3, int var4) {
         ItemStack var5 = new ItemStack(var1);
         try {
            LeatherArmorMeta var6 = (LeatherArmorMeta)var5.getItemMeta();
            if (var6 != null) {
               var6.setColor(Color.fromRGB(var2, var3, var4));
               var5.setItemMeta(var6);
            }
         } catch (Throwable var7) {}
         return var5;
      }

      private void spawnSanta() {
         Location var1 = FronChrismasPlugin.this.getCenter();
         if (var1.getWorld() == null) {
            FronChrismasPlugin.this.getLogger().severe("Cannot spawn Santa: world is null!");
            return;
         }

         double var2 = FronChrismasPlugin.this.getConfig().getDouble("event.flight-height", 30.0);
         Location var4 = var1.clone().add(0.0, var2, 0.0);
         World var5 = var4.getWorld();

         try {
            EntityType var6;
            try {
               var6 = EntityType.valueOf("OAK_BOAT");
            } catch (Throwable var9) {
               var6 = EntityType.BOAT;
            }
            this.sleigh = (Boat)var5.spawnEntity(var4.clone(), var6);
            this.sleigh.setInvulnerable(true);
            this.sleigh.setGravity(false);
            this.sleigh.setPersistent(false);
            try { this.sleigh.setSilent(true); } catch (Throwable var8) {}
         } catch (Throwable var10) {
            FronChrismasPlugin.this.getLogger().warning("Could not spawn boat: " + var10.getMessage());
            this.sleigh = null;
         }

         this.santa = (ArmorStand)var5.spawnEntity(var4.clone(), EntityType.ARMOR_STAND);
         this.santa.setVisible(true);
         this.santa.setGravity(false);
         this.santa.setInvulnerable(true);
         this.santa.setCustomName(ChatColor.translateAlternateColorCodes('&', "&c&l❄ ДЕД МОРОЗ ❄"));
         this.santa.setCustomNameVisible(true);
         this.santa.setSmall(false);
         this.santa.setBasePlate(false);
         this.santa.setArms(true);
         this.santa.setCollidable(false);
         this.santa.setPersistent(false);
         this.santa.setRightArmPose(new EulerAngle(-0.8, 0.0, 0.6));
         this.santa.setLeftArmPose(new EulerAngle(-0.8, 0.0, -0.6));
         
         this.santa.getEquipment().setHelmet(new ItemStack(Material.PLAYER_HEAD));
         this.santa.getEquipment().setChestplate(this.coloredLeather(Material.LEATHER_CHESTPLATE, 180, 20, 20));
         this.santa.getEquipment().setLeggings(this.coloredLeather(Material.LEATHER_LEGGINGS, 20, 20, 80));
         this.santa.getEquipment().setBoots(this.coloredLeather(Material.LEATHER_BOOTS, 40, 40, 40));
         this.santa.getEquipment().setItemInMainHand(new ItemStack(Material.DIAMOND_SWORD));
         this.santa.getEquipment().setItemInOffHand(new ItemStack(Material.SPRUCE_SAPLING));
         this.santa.getEquipment().setHelmetDropChance(0.0F);
         this.santa.getEquipment().setChestplateDropChance(0.0F);
         this.santa.getEquipment().setLeggingsDropChance(0.0F);
         this.santa.getEquipment().setBootsDropChance(0.0F);
         this.santa.getEquipment().setItemInMainHandDropChance(0.0F);
         this.santa.getEquipment().setItemInOffHandDropChance(0.0F);
         this.santa.getPersistentDataContainer().set(FronChrismasPlugin.this.giftKey, PersistentDataType.STRING, "santa");

         if (this.sleigh != null) {
            this.sleigh.addPassenger(this.santa);
         }

         var5.playSound(var4, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 2.0F, 1.0F);
         var5.playSound(var4, Sound.ENTITY_PLAYER_LEVELUP, 1.0F, 0.5F);
         var5.spawnParticle(Particle.FIREWORK, var4, 120, 2.0, 2.0, 2.0, 0.2);
         var5.spawnParticle(Particle.SNOWFLAKE, var4, 250, 3.0, 3.0, 3.0, 0.1);
         var5.spawnParticle(Particle.TOTEM_OF_UNDYING, var4, 40, 1.0, 1.0, 1.0, 0.1);
         
         FronChrismasPlugin.this.getLogger().info("Ded Moroz spawned and seated in sleigh at " + var4.getBlockX() + " " + var4.getBlockY() + " " + var4.getBlockZ());
      }

      private void teleportSleigh(Location var1) {
         if (this.santa != null && this.santa.isValid()) {
            Vector var2 = var1.toVector().subtract(this.santa.getLocation().toVector());
            if (var2.lengthSquared() > 0.001) {
               var1 = var1.clone();
               var1.setDirection(var2);
            }
         }
         if (this.sleigh != null && this.sleigh.isValid()) {
            this.sleigh.teleport(var1.clone());
         }
      }

      public void run() {
         if (FronChrismasPlugin.this.eventActive && FronChrismasPlugin.this.eventRunning) {
            if (this.santa == null || !this.santa.isValid() || this.sleigh == null || !this.sleigh.isValid()) {
               FronChrismasPlugin.this.getLogger().warning("Santa or sleigh entity lost, trying respawn...");
               this.spawnSanta();
               if (this.santa == null || !this.santa.isValid() || this.sleigh == null || !this.sleigh.isValid()) {
                  this.cancel();
                  return;
               }
            }

            ++this.tick;
            this.angle += FronChrismasPlugin.this.getConfig().getDouble("event.flight-speed", 0.05);
            Location var1 = FronChrismasPlugin.this.getCenter();
            double var2 = FronChrismasPlugin.this.getConfig().getDouble("event.flight-radius", 25.0);
            double var4 = FronChrismasPlugin.this.getConfig().getDouble("event.flight-height", 30.0);
            double var6 = Math.sin((double)this.tick * 0.1) * 2.5;
            double var8 = var1.getX() + Math.cos(this.angle) * (var2 + var6);
            double var10 = var1.getZ() + Math.sin(this.angle) * (var2 + var6);
            double var12 = var1.getY() + var4 + Math.sin((double)this.tick * 0.12) * 2.0;
            Location var14 = new Location(var1.getWorld(), var8, var12, var10);
            double var15 = -Math.sin(this.angle);
            double var17 = Math.cos(this.angle);
            var14.setDirection(new Vector(var15, 0.0, var17));
            
            this.teleportSleigh(var14);
            
            World var19 = var14.getWorld();
            var19.spawnParticle(Particle.SNOWFLAKE, var14, 20, 1.8, 0.8, 1.8, 0.04);
            var19.spawnParticle(Particle.END_ROD, var14.clone().add(0.0, 0.3, 0.0), 6, 0.6, 0.3, 0.6, 0.02);
            var19.spawnParticle(Particle.FIREWORK, var14.clone().add(-var15 * 2.0, 0.0, -var17 * 2.0), 3, 0.3, 0.2, 0.3, 0.01);
            
            if (this.tick % 15 == 0) {
               var19.playSound(var14, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.2F, 1.4F);
            }

            if (this.giftCooldown <= 0) {
               var19.spawnParticle(Particle.CLOUD, var14, 25, 0.5, 0.5, 0.5, 0.05);
               var19.spawnParticle(Particle.HAPPY_VILLAGER, var14, 15, 0.8, 0.8, 0.8, 0.0);
               var19.playSound(var14, Sound.ENTITY_SNOWBALL_THROW, 1.5F, 0.7F);
               var19.playSound(var14, Sound.ENTITY_ITEM_PICKUP, 1.0F, 0.5F);
               FronChrismasPlugin.this.dropGift(var14.clone().add(0.0, -0.5, 0.0));
               this.giftCooldown = this.minInterval + FronChrismasPlugin.this.random.nextInt(Math.max(1, this.maxInterval - this.minInterval + 1));
            } else {
               --this.giftCooldown;
            }
         } else {
            this.cancel();
         }
      }

      Location getSantaLocation() {
         if (this.sleigh != null && this.sleigh.isValid()) {
            return this.sleigh.getLocation().clone();
         } else if (this.santa != null && this.santa.isValid()) {
            return this.santa.getLocation().clone();
         }
         return null;
      }

      void despawn() {
         Location var1 = null;
         if (this.sleigh != null && this.sleigh.isValid()) {
            var1 = this.sleigh.getLocation();
         } else if (this.santa != null && this.santa.isValid()) {
            var1 = this.santa.getLocation();
         }

         if (var1 != null) {
            var1.getWorld().spawnParticle(Particle.FIREWORK, var1, 150, 2.0, 2.0, 2.0, 0.3);
            var1.getWorld().spawnParticle(Particle.SNOWFLAKE, var1, 300, 3.0, 3.0, 3.0, 0.2);
            var1.getWorld().playSound(var1, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 2.0F, 1.0F);
         }

         if (this.santa != null && this.santa.isValid()) {
            this.santa.remove();
         }
         if (this.sleigh != null && this.sleigh.isValid()) {
            this.sleigh.remove();
         }

         this.santa = null;
         this.sleigh = null;
      }
   }

   static class GiftData {
      Item item;
      TextDisplay display;
      GiftReward reward;
      Location target;
      int ticks = 0;
      boolean landed = false;

      GiftData(Item var1, TextDisplay var2, GiftReward var3, Location var4) {
         this.item = var1;
         this.display = var2;
         this.reward = var3;
         this.target = var4;
      }
   }

   static class GiftReward {
      String id;
      String displayName;
      String material;
      String type;
      int amount;
      String command;
   }
}
