package pl.dysk;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;

public class DyskPlugin extends JavaPlugin implements Listener {

    enum Moc {
        WIATR("Fragment Wiatru", Material.FEATHER, NamedTextColor.WHITE, 15, "3 dashe w górę, 4. klik: uderzenie w dół"),
        PIEKLO("Fragment Piekła", Material.BLAZE_POWDER, NamedTextColor.RED, 15, "Fala ognia wyrzuca wrogów"),
        MROZ("Fragment Mrozu", Material.PRISMARINE_SHARD, NamedTextColor.AQUA, 20, "Zamraża wrogów w bryłach lodu"),
        WSCHOD("Fragment Wschodu", Material.GOLD_NUGGET, NamedTextColor.GOLD, 20, "Oślepia wrogów na 5 s");

        final String nazwa, opis;
        final Material material;
        final NamedTextColor kolor;
        final int cooldown;

        Moc(String nazwa, Material material, NamedTextColor kolor, int cooldown, String opis) {
            this.nazwa = nazwa; this.material = material; this.kolor = kolor;
            this.cooldown = cooldown; this.opis = opis;
        }
    }

    private NamespacedKey typKey, trybKey, recepturaKey;
    private final Map<String, Long> cooldowny = new HashMap<>();
    private final Map<UUID, Integer> dashe = new HashMap<>();
    private final Set<UUID> slam = new HashSet<>(), bezUpadku = new HashSet<>(), lot = new HashSet<>(), zamrozeni = new HashSet<>();

    @Override
    public void onEnable() {
        typKey = new NamespacedKey(this, "typ");
        trybKey = new NamespacedKey(this, "tryb");
        recepturaKey = new NamespacedKey(this, "dysk");

        ShapelessRecipe r = new ShapelessRecipe(recepturaKey, dysk());
        for (Moc m : Moc.values()) r.addIngredient(new RecipeChoice.ExactChoice(fragment(m)));
        getServer().addRecipe(r);
        getServer().getPluginManager().registerEvents(this, this);
    }

    private ItemStack item(Material mat, String typ, Component nazwa, List<String> opis) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(nazwa.decoration(TextDecoration.ITALIC, false));
        meta.lore(opis.stream().map(s -> (Component) Component.text(s, NamedTextColor.GRAY)).toList());
        meta.getPersistentDataContainer().set(typKey, PersistentDataType.STRING, typ);
        meta.setEnchantmentGlintOverride(typ.equals("DYSK"));
        meta.setMaxStackSize(1);
        meta.setItemModel(new NamespacedKey(this, typ.toLowerCase(Locale.ROOT)));
        it.setItemMeta(meta);
        return it;
    }

    private ItemStack fragment(Moc m) {
        return item(m.material, m.name(), Component.text(m.nazwa, m.kolor),
                List.of("PPM: " + m.opis, "Czas odnowienia: " + m.cooldown + " s"));
    }

    private ItemStack dysk() {
        return item(Material.NETHER_STAR, "DYSK", Component.text("GOD DISC", NamedTextColor.LIGHT_PURPLE),
                List.of("PPM: rzut z odbiciami", "Shift + PPM: lot i dyski z góry"));
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack it = e.getItem();
        if (it == null || !it.hasItemMeta()) return;
        ItemMeta meta = it.getItemMeta();
        String typ = meta.getPersistentDataContainer().get(typKey, PersistentDataType.STRING);
        if (typ == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();

        if (!typ.equals("DYSK")) {
            uzyj(p, Moc.valueOf(typ));
        } else if (lot.contains(p.getUniqueId())) {
            if (gotowe(p, "maly", 500)) maly(p);
        } else if (p.isSneaking()) {
            if (gotowe(p, "lot", 30_000)) lot(p);
        } else if (gotowe(p, "rzut", 5_000)) {
            rzut(p, this::combo);
        }
    }

    private boolean gotowe(Player p, String nazwa, long ms) {
        String klucz = p.getUniqueId() + ":" + nazwa;
        long teraz = System.currentTimeMillis(), koniec = cooldowny.getOrDefault(klucz, 0L);
        if (teraz < koniec) {
            p.sendActionBar(Component.text("Poczekaj " + ((koniec - teraz) / 1000 + 1) + " s", NamedTextColor.GRAY));
            return false;
        }
        cooldowny.put(klucz, teraz + ms);
        return true;
    }

    private List<LivingEntity> wrogowie(Player p, double r) {
        return p.getNearbyEntities(r, r, r).stream()
                .filter(x -> x instanceof LivingEntity && !(x instanceof ArmorStand))
                .filter(x -> !(x instanceof Player g && (g.getGameMode() == GameMode.CREATIVE || g.getGameMode() == GameMode.SPECTATOR)))
                .map(x -> (LivingEntity) x).toList();
    }

    private void uzyj(Player p, Moc m) {
        if (m == Moc.WIATR) { wiatr(p); return; }
        if (!gotowe(p, m.name(), m.cooldown * 1000L)) return;
        switch (m) {
            case PIEKLO -> {
                p.getWorld().spawnParticle(Particle.FLAME, p.getLocation().add(0, 1, 0), 300, 3, 0.5, 3, 0.05);
                wrogowie(p, 6).forEach(w -> ogien(p, w));
            }
            case MROZ -> wrogowie(p, 6).forEach(w -> zamroz(p, w));
            case WSCHOD -> wrogowie(p, 8).forEach(this::oslep);
            default -> { }
        }
        p.playSound(p.getLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, 1f, 1.2f);
    }

    private void wiatr(Player p) {
        UUID id = p.getUniqueId();
        int n = dashe.getOrDefault(id, 0);
        if (n == 0 && !gotowe(p, "WIATR", 15_000)) return;
        bezUpadku.add(id);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 30, 0.4, 0.2, 0.4, 0.05);
        if (n < 3) {
            dashe.put(id, n + 1);
            p.setVelocity(p.getLocation().getDirection().setY(0).multiply(0.3).setY(1.0));
            return;
        }
        if (slam.contains(id)) return;
        slam.add(id);
        new BukkitRunnable() {
            int t;
            public void run() {
                if (!p.isOnline() || p.isDead() || t++ > 100) { koniec(); return; }
                if (t > 2 && p.isOnGround()) {
                    p.getWorld().spawnParticle(Particle.EXPLOSION, p.getLocation(), 8, 2, 0.2, 2);
                    wrogowie(p, 4).forEach(w -> w.damage(10, p));
                    koniec();
                } else p.setVelocity(new Vector(0, -2.5, 0));
            }
            void koniec() { dashe.remove(id); slam.remove(id); cancel(); }
        }.runTaskTimer(this, 0, 1);
    }

    private void ogien(Player p, LivingEntity w) {
        Vector v = w.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
        if (v.lengthSquared() > 0.01) v.normalize();
        w.damage(6, p);
        w.setFireTicks(60);
        w.setVelocity(v.multiply(1.1).setY(1.0));
    }

    private void oslep(LivingEntity w) {
        w.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 100, 0));
        if (w instanceof Mob m) m.setTarget(null);
    }

    private void zamroz(Player p, LivingEntity w) {
        if (!zamrozeni.add(w.getUniqueId())) return;
        Location stop = w.getLocation();
        BlockDisplay lod = w.getWorld().spawn(new Location(w.getWorld(), stop.getX(), stop.getY(), stop.getZ()), BlockDisplay.class, d -> {
            d.setBlock(Material.ICE.createBlockData());
            d.setPersistent(false);
            d.setTransformation(new Transformation(new Vector3f(-0.6f, 0, -0.6f), new Quaternionf(),
                    new Vector3f(1.2f, 2.2f, 1.2f), new Quaternionf()));
        });
        new BukkitRunnable() {
            int t;
            public void run() {
                if (t++ >= 80 || !w.isValid() || w.isDead()) {
                    lod.remove(); zamrozeni.remove(w.getUniqueId()); cancel(); return;
                }
                Location l = stop.clone();
                l.setRotation(w.getLocation().getYaw(), w.getLocation().getPitch());
                w.teleport(l);
                w.setFreezeTicks(w.getMaxFreezeTicks());
                if (t % 20 == 0) w.damage(2, p);
            }
        }.runTaskTimer(this, 0, 1);
    }

    // lecacy dysk: leci 30 kratek, przy trafieniu wywoluje akcje
    private void rzut(Player p, BiConsumer<Player, LivingEntity> trafienie) {
        Location start = p.getEyeLocation();
        Vector krok = start.getDirection().multiply(2);
        ItemDisplay d = start.getWorld().spawn(start, ItemDisplay.class, x -> {
            x.setItemStack(dysk());
            x.setBillboard(Display.Billboard.CENTER);
            x.setPersistent(false);
        });
        new BukkitRunnable() {
            final Location l = start.clone();
            int t;
            public void run() {
                RayTraceResult r = l.getWorld().rayTrace(l, krok, 2, FluidCollisionMode.NEVER, true, 0.5,
                        x -> x instanceof LivingEntity && !(x instanceof ArmorStand) && !x.equals(p)
                                && !(x instanceof Player g && (g.getGameMode() == GameMode.CREATIVE || g.getGameMode() == GameMode.SPECTATOR)));
                if (r != null || t++ >= 15) {
                    if (r != null && r.getHitEntity() instanceof LivingEntity w) trafienie.accept(p, w);
                    d.remove(); cancel(); return;
                }
                d.teleport(l.add(krok));
                l.getWorld().spawnParticle(Particle.END_ROD, l, 3, 0, 0, 0, 0);
            }
        }.runTaskTimer(this, 0, 1);
        p.playSound(start, Sound.ITEM_TRIDENT_THROW, 1f, 1.4f);
    }

    private void combo(Player p, LivingEntity w) {
        new BukkitRunnable() {
            int n;
            public void run() {
                if (!w.isValid() || w.isDead() || n > 5) { cancel(); return; }
                Location cel = w.getLocation().add(0, 1, 0);
                Vector v = Vector.getRandom().subtract(new Vector(0.5, 0.2, 0.5)).normalize().multiply(6);
                for (double i = 0; i <= 1; i += 0.05)
                    w.getWorld().spawnParticle(Particle.END_ROD, cel.clone().add(v.clone().multiply(i)), 1, 0, 0, 0, 0);
                w.setNoDamageTicks(0);
                w.damage(8, p);
                w.getWorld().playSound(cel, Sound.ITEM_TRIDENT_HIT, 1f, 1.5f);
                n++;
            }
        }.runTaskTimer(this, 0, 3);
    }

    private void maly(Player p) {
        rzut(p, (g, w) -> {
            w.damage(4, g);
            switch (ThreadLocalRandom.current().nextInt(6)) {
                case 0 -> zamroz(g, w);
                case 1 -> ogien(g, w);
                case 2 -> oslep(w);
                default -> { }
            }
        });
    }

    private void lot(Player p) {
        UUID id = p.getUniqueId();
        lot.add(id);
        bezUpadku.add(id);
        p.setVelocity(new Vector(0, 1.9, 0));
        new BukkitRunnable() {
            int t;
            public void run() {
                if (!lot.contains(id)) { cancel(); return; }
                t++;
                if (t == 18) { p.setAllowFlight(true); p.setFlying(true); }
                if (t >= 118 || p.isDead()) { koniecLotu(p); cancel(); }
            }
        }.runTaskTimer(this, 0, 1);
    }

    private void koniecLotu(Player p) {
        if (!lot.remove(p.getUniqueId())) return;
        if (p.getGameMode() != GameMode.CREATIVE && p.getGameMode() != GameMode.SPECTATOR) {
            p.setFlying(false);
            p.setAllowFlight(false);
            efekt(p, PotionEffectType.SLOW_FALLING, 6, 0);
        }
    }

    private void efekt(Player p, PotionEffectType typ, int sekundy, int poziom) {
        p.addPotionEffect(new PotionEffect(typ, sekundy * 20, poziom));
    }

    @EventHandler
    public void onUpadek(EntityDamageEvent e) {
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && bezUpadku.remove(e.getEntity().getUniqueId()))
            e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        koniecLotu(e.getPlayer());
        dashe.remove(e.getPlayer().getUniqueId());
    }

    @Override
    public void onDisable() {
        Bukkit.getOnlinePlayers().forEach(this::koniecLotu);
    }

    private void rozrzuc(World w, Location srodek) {
        ThreadLocalRandom los = ThreadLocalRandom.current();
        for (Moc m : Moc.values()) {
            int x = srodek.getBlockX() + los.nextInt(-2000, 2001), z = srodek.getBlockZ() + los.nextInt(-2000, 2001);
            Location l = w.getHighestBlockAt(x, z).getLocation().add(0.5, 1, 0.5);
            Item i = w.dropItem(l, fragment(m));
            i.setUnlimitedLifetime(true);
            i.setInvulnerable(true);
            i.setGlowing(true);
            getLogger().info(m.nazwa + ": " + x + " " + l.getBlockY() + " " + z);
        }
    }

    // fragmentow nie mozna zuzyc w zwyklych recepturach (np. proszek blaze)
    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        if (e.getRecipe() instanceof Keyed k && k.getKey().equals(recepturaKey)) return;
        for (ItemStack it : e.getInventory().getMatrix()) {
            if (it != null && it.hasItemMeta()
                    && it.getItemMeta().getPersistentDataContainer().has(typKey)) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] args) {
        if (args.length < 1) return false;
        if (args[0].equalsIgnoreCase("rozrzuc")) {
            World w = s instanceof Player p ? p.getWorld() : Bukkit.getWorlds().getFirst();
            rozrzuc(w, w.getSpawnLocation());
            s.sendMessage("Fragmenty rozrzucone, koordynaty są w konsoli.");
            return true;
        }
        Player cel = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : (s instanceof Player p ? p : null);
        if (cel == null) {
            s.sendMessage("Nie ma takiego gracza.");
            return true;
        }
        ItemStack it;
        if (args[0].equalsIgnoreCase("dysk")) {
            it = dysk();
        } else {
            try {
                it = fragment(Moc.valueOf(args[0].toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }
        cel.getInventory().addItem(it);
        return true;
    }
}
