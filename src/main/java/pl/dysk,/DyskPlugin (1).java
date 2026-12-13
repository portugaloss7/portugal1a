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
import java.util.function.Consumer;

public class DyskPlugin extends JavaPlugin implements Listener {

    enum Moc {
        NIEBIOSA("Fragment Niebios", Material.FEATHER, NamedTextColor.WHITE, 20, "Błyskawiczny Wylot: 3 dashe, 4. w dół tam, gdzie patrzysz"),
        PIEKLO("Fragment Piekieł", Material.BLAZE_POWDER, NamedTextColor.RED, 20, "Odepchnięcie Płomieniami"),
        MROZ("Fragment Mrozu", Material.PRISMARINE_SHARD, NamedTextColor.AQUA, 20, "Zamrożenie w Bryle Lodu"),
        WSCHOD("Fragment Wschodu", Material.GOLD_NUGGET, NamedTextColor.GOLD, 20, "Oślepienie Słońcem");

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
    private final Set<UUID> slam = new HashSet<>(), bezUpadku = new HashSet<>(), zamrozeni = new HashSet<>();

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
        meta.lore(opis.stream().map(s -> (Component) Component.text(s, typ.equals("DYSK") ? NamedTextColor.RED : NamedTextColor.GRAY)).toList());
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
        return item(Material.NETHER_STAR, "DYSK",
                Component.text("✦ Boski Dysk ✦", NamedTextColor.DARK_RED).decorate(TextDecoration.BOLD),
                List.of("PPM: Boski Rzut (odbija się od celu)", "Shift + PPM: Atak Furii (5 dysków)", "Czas odnowienia: 5 s"));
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

        if (typ.equals("DYSK")) {
            if (p.isSneaking()) {
                if (gotowe(p, "furia", 5_000)) furia(p);
            } else if (gotowe(p, "rzut", 5_000)) {
                rzut(p, p.getEyeLocation().getDirection(), this::combo);
            }
            return;
        }
        for (Moc m : Moc.values()) if (m.name().equals(typ)) uzyj(p, m);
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
        if (m == Moc.NIEBIOSA) { niebiosa(p); return; }
        if (!gotowe(p, m.name(), m.cooldown * 1000L)) return;
        switch (m) {
            case PIEKLO -> {
                fala(p.getLocation(), Particle.FLAME, Color.fromRGB(255, 80, 0));
                wrogowie(p, 6).forEach(w -> ogien(p, w));
                p.playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1f, 0.6f);
            }
            case MROZ -> strzal(p, Particle.SNOWFLAKE, Color.fromRGB(130, 210, 255), w -> zamroz(p, w));
            case WSCHOD -> strzal(p, Particle.END_ROD, Color.fromRGB(255, 200, 30), this::oslep);
            default -> { }
        }
    }

    private void pyl(Location l, Color kolor, int ile, double r) {
        l.getWorld().spawnParticle(Particle.DUST, l, ile, r, r, r, 0, new Particle.DustOptions(kolor, 1.4f));
    }

    // rozchodzacy sie pierscien
    private void fala(Location srodek, Particle czastka, Color kolor) {
        Location c = srodek.clone().add(0, 0.3, 0);
        new BukkitRunnable() {
            double r = 1;
            public void run() {
                if (r > 7) { cancel(); return; }
                for (int i = 0; i < 36; i++) {
                    double a = i * Math.PI / 18;
                    Location l = c.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r);
                    l.getWorld().spawnParticle(czastka, l, 2, 0.1, 0.3, 0.1, 0.02);
                    pyl(l, kolor, 1, 0.1);
                }
                r += 1;
            }
        }.runTaskTimer(this, 0, 1);
    }

    private void strzal(Player p, Particle czastka, Color kolor, Consumer<LivingEntity> akcja) {
        Location start = p.getEyeLocation();
        Vector kier = start.getDirection();
        RayTraceResult r = start.getWorld().rayTrace(start, kier, 25, FluidCollisionMode.NEVER, true, 0.6, x -> cel(p, x));
        double dystans = r == null ? 25 : r.getHitPosition().distance(start.toVector());
        for (double d = 1; d < dystans; d += 0.3) {
            Location l = start.clone().add(kier.clone().multiply(d));
            l.getWorld().spawnParticle(czastka, l, 1, 0.05, 0.05, 0.05, 0.01);
            pyl(l, kolor, 2, 0.15);
        }
        if (r != null && r.getHitEntity() instanceof LivingEntity w) akcja.accept(w);
        p.playSound(start, Sound.ENTITY_EVOKER_CAST_SPELL, 1f, 1.4f);
    }

    private void niebiosa(Player p) {
        UUID id = p.getUniqueId();
        int n = dashe.getOrDefault(id, 0);
        if (slam.contains(id)) return;
        if (n == 0 && !gotowe(p, "NIEBIOSA", 20_000)) return;
        bezUpadku.add(id);
        fala(p.getLocation(), Particle.CLOUD, Color.WHITE);
        p.getWorld().spawnParticle(Particle.FIREWORK, p.getLocation(), 40, 0.3, 0.3, 0.3, 0.15);
        p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 1f, 1.5f);
        if (n < 3) {
            dashe.put(id, n + 1);
            p.setVelocity(p.getLocation().getDirection().setY(0).multiply(0.3).setY(1.0));
            return;
        }
        slam.add(id);
        Vector lot = p.getLocation().getDirection().multiply(2.2);
        lot.setY(Math.min(lot.getY(), -1.2));
        new BukkitRunnable() {
            int t;
            public void run() {
                if (!p.isOnline() || p.isDead() || t++ > 100) { stop(); return; }
                if (t > 2 && p.isOnGround()) {
                    p.getWorld().spawnParticle(Particle.EXPLOSION, p.getLocation(), 10, 2, 0.2, 2);
                    fala(p.getLocation(), Particle.END_ROD, Color.WHITE);
                    wrogowie(p, 4).forEach(w -> w.damage(10, p));
                    stop();
                    return;
                }
                p.setVelocity(lot);
                p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation(), 8, 0.3, 0.3, 0.3, 0.02);
                pyl(p.getLocation(), Color.fromRGB(190, 230, 255), 10, 0.5);
            }
            void stop() { dashe.remove(id); slam.remove(id); cancel(); }
        }.runTaskTimer(this, 0, 1);
    }

    private void ogien(Player p, LivingEntity w) {
        Vector v = w.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
        if (v.lengthSquared() > 0.01) v.normalize();
        w.damage(6, p);
        w.setFireTicks(60);
        w.setVelocity(v.multiply(1.6).setY(0.6));
        w.getWorld().spawnParticle(Particle.LAVA, w.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4);
    }

    private void oslep(LivingEntity w) {
        w.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 120, 0));
        w.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 120, 2));
        if (w instanceof Mob m) m.setTarget(null);
        new BukkitRunnable() {
            int t;
            public void run() {
                if (t >= 120 || !w.isValid() || w.isDead()) { cancel(); return; }
                for (int i = 0; i < 4; i++) {
                    double a = t * 0.2 + i * Math.PI / 2;
                    Location l = w.getLocation().add(Math.cos(a) * 0.7, w.getHeight() + 0.4, Math.sin(a) * 0.7);
                    l.getWorld().spawnParticle(Particle.END_ROD, l, 1, 0, 0, 0, 0);
                    pyl(l, Color.fromRGB(255, 215, 0), 2, 0.05);
                }
                t += 2;
            }
        }.runTaskTimer(this, 0, 2);
    }

    private void zamroz(Player p, LivingEntity w) {
        if (!zamrozeni.add(w.getUniqueId())) return;
        Location stop = w.getLocation();
        List<BlockDisplay> lod = new ArrayList<>();
        ThreadLocalRandom los = ThreadLocalRandom.current();
        for (int i = 0; i < 16; i++) {
            double a = i * 2.4, wys = (i / 16.0) * w.getHeight();
            float r = (float) los.nextDouble(0.3, 0.6);
            Location l = new Location(w.getWorld(), stop.getX() + Math.cos(a) * 0.45, stop.getY() + wys, stop.getZ() + Math.sin(a) * 0.45);
            lod.add(w.getWorld().spawn(l, BlockDisplay.class, d -> {
                d.setBlock((r > 0.45f ? Material.ICE : Material.BLUE_ICE).createBlockData());
                d.setPersistent(false);
                d.setTransformation(new Transformation(new Vector3f(-r / 2, 0, -r / 2),
                        new Quaternionf().rotateY((float) a).rotateX(0.3f), new Vector3f(r, r, r), new Quaternionf()));
            }));
        }
        w.getWorld().playSound(stop, Sound.BLOCK_GLASS_BREAK, 1f, 0.6f);
        new BukkitRunnable() {
            int t;
            public void run() {
                if (t++ >= 80 || !w.isValid() || w.isDead()) {
                    lod.forEach(BlockDisplay::remove);
                    w.getWorld().spawnParticle(Particle.SNOWFLAKE, stop.clone().add(0, 1, 0), 60, 0.5, 0.8, 0.5, 0.1);
                    zamrozeni.remove(w.getUniqueId());
                    cancel();
                    return;
                }
                Location l = stop.clone();
                l.setRotation(w.getLocation().getYaw(), w.getLocation().getPitch());
                w.teleport(l);
                w.setFreezeTicks(w.getMaxFreezeTicks());
                if (t % 5 == 0) w.getWorld().spawnParticle(Particle.SNOWFLAKE, l.clone().add(0, 1, 0), 6, 0.5, 0.8, 0.5, 0.01);
                if (t % 20 == 0) w.damage(2, p);
            }
        }.runTaskTimer(this, 0, 1);
    }

    private boolean cel(Player p, Entity x) {
        return x instanceof LivingEntity && !(x instanceof ArmorStand) && !x.equals(p)
                && !(x instanceof Player g && (g.getGameMode() == GameMode.CREATIVE || g.getGameMode() == GameMode.SPECTATOR));
    }

    // wirujacy, plaski dysk
    private void rzut(Player p, Vector kier, BiConsumer<Player, LivingEntity> trafienie) {
        Location start = p.getEyeLocation().subtract(0, 0.3, 0);
        start.setRotation(0, 0);
        Vector krok = kier.clone().normalize().multiply(1.5);
        ItemDisplay d = start.getWorld().spawn(start, ItemDisplay.class, x -> {
            x.setItemStack(dysk());
            x.setPersistent(false);
            x.setTeleportDuration(1);
        });
        new BukkitRunnable() {
            final Location l = start.clone();
            int t;
            public void run() {
                RayTraceResult r = l.getWorld().rayTrace(l, krok, 1.5, FluidCollisionMode.NEVER, true, 0.6, x -> cel(p, x));
                if (r != null || t++ >= 20) {
                    if (r != null && r.getHitEntity() instanceof LivingEntity w) trafienie.accept(p, w);
                    l.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, l, 30, 0.2, 0.2, 0.2, 0.4);
                    d.remove();
                    cancel();
                    return;
                }
                d.teleport(l.add(krok));
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(1);
                d.setTransformation(new Transformation(new Vector3f(),
                        new Quaternionf().rotateY(t * 1.3f).rotateX((float) Math.PI / 2),
                        new Vector3f(1.3f, 1.3f, 1.3f), new Quaternionf()));
                pyl(l, Color.fromRGB(220, 20, 30), 8, 0.25);
                pyl(l, Color.fromRGB(255, 170, 40), 3, 0.15);
                l.getWorld().spawnParticle(Particle.FLAME, l, 3, 0.1, 0.1, 0.1, 0.02);
            }
        }.runTaskTimer(this, 0, 1);
        p.playSound(start, Sound.ITEM_TRIDENT_THROW, 1f, 1.2f);
    }

    private void furia(Player p) {
        fala(p.getLocation(), Particle.FLAME, Color.fromRGB(200, 0, 0));
        p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.7f, 1.5f);
        for (int kat = -2; kat <= 2; kat++) {
            rzut(p, p.getEyeLocation().getDirection().rotateAroundY(Math.toRadians(kat * 12)), (g, w) -> {
                w.setNoDamageTicks(0);
                w.damage(12, g);
                w.getWorld().spawnParticle(Particle.EXPLOSION, w.getLocation().add(0, 1, 0), 2);
            });
        }
    }

    private void combo(Player p, LivingEntity w) {
        new BukkitRunnable() {
            int n;
            public void run() {
                if (!w.isValid() || w.isDead() || n > 5) { cancel(); return; }
                Location c = w.getLocation().add(0, 1, 0);
                Vector v = Vector.getRandom().subtract(new Vector(0.5, 0.2, 0.5)).normalize().multiply(6);
                for (double i = 0; i <= 1; i += 0.04)
                    pyl(c.clone().add(v.clone().multiply(i)), Color.fromRGB(230, 20, 40), 2, 0.05);
                w.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, c, 25, 0.3, 0.5, 0.3, 0.3);
                w.setNoDamageTicks(0);
                w.damage(8, p);
                w.getWorld().playSound(c, Sound.ITEM_TRIDENT_HIT, 1f, 1.5f);
                n++;
            }
        }.runTaskTimer(this, 0, 3);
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
        dashe.remove(e.getPlayer().getUniqueId());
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
        if (args.length < 1) {
            s.sendMessage("/dysk <niebiosa|pieklo|mroz|wschod|dysk|rozrzuc> [gracz]");
            return true;
        }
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
                s.sendMessage("Użyj: niebiosa, pieklo, mroz, wschod albo dysk");
                return true;
            }
        }
        cel.getInventory().addItem(it);
        return true;
    }
}
