package pl.dysk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Keyed;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public class DyskPlugin extends JavaPlugin implements Listener {

    private static final Color CZERWONY = Color.fromRGB(230, 10, 10);
    private static final Color CIEMNY_CZERWONY = Color.fromRGB(100, 0, 0);

    private NamespacedKey typKey;
    private NamespacedKey trybKey;
    private NamespacedKey recepturaKey;
    private final Map<String, Long> cooldowny = new HashMap<>();
    private final Map<UUID, Integer> dashe = new HashMap<>();
    private final Set<UUID> slam = new HashSet<>();
    private final Set<UUID> bezUpadku = new HashSet<>();
    private final Set<UUID> lot = new HashSet<>();
    private final Set<UUID> zamrozeni = new HashSet<>();

    @Override
    public void onEnable() {
        this.typKey = new NamespacedKey(this, "typ");
        this.trybKey = new NamespacedKey(this, "tryb");
        this.recepturaKey = new NamespacedKey(this, "dysk");
        ShapelessRecipe r = new ShapelessRecipe(this.recepturaKey, this.dysk());
        for (Moc m : Moc.values()) {
            r.addIngredient(new RecipeChoice.ExactChoice(this.fragment(m)));
        }
        this.getServer().addRecipe(r);
        this.getServer().getPluginManager().registerEvents(this, this);
    }

    // ------------------------------------------------------------------
    //  PRZEDMIOTY / GUI
    // ------------------------------------------------------------------

    private Component tekst(String s, TextColor kolor) {
        return Component.text(s, kolor).decoration(TextDecoration.ITALIC, false);
    }

    private Component pogrubiony(String s, TextColor kolor) {
        return Component.text(s, kolor).decorate(TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false);
    }

    private Component etykieta(String nazwa, String wartosc, TextColor kolorWartosci) {
        return Component.text("\u2022 ", NamedTextColor.DARK_GRAY)
                .append(Component.text(nazwa + ": ", NamedTextColor.GRAY))
                .append(Component.text(wartosc, kolorWartosci))
                .decoration(TextDecoration.ITALIC, false);
    }

    private Component gradient(String s, int c1, int c2, boolean pogrub) {
        Component wynik = Component.empty();
        int n = Math.max(1, s.length() - 1);
        for (int i = 0; i < s.length(); i++) {
            double f = (double) i / n;
            int r = (int) (((c1 >> 16) & 255) * (1 - f) + ((c2 >> 16) & 255) * f);
            int g = (int) (((c1 >> 8) & 255) * (1 - f) + ((c2 >> 8) & 255) * f);
            int b = (int) ((c1 & 255) * (1 - f) + (c2 & 255) * f);
            Component znak = Component.text(String.valueOf(s.charAt(i)), TextColor.color(r, g, b));
            if (pogrub) {
                znak = znak.decorate(TextDecoration.BOLD);
            }
            wynik = wynik.append(znak);
        }
        return wynik.decoration(TextDecoration.ITALIC, false);
    }

    private ItemStack item(Material mat, String typ, Component nazwa, List<Component> opis) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(nazwa.decoration(TextDecoration.ITALIC, false));
        meta.lore(opis);
        meta.getPersistentDataContainer().set(this.typKey, PersistentDataType.STRING, typ);
        meta.setEnchantmentGlintOverride(typ.equals("DYSK"));
        meta.setMaxStackSize(1);
        meta.setItemModel(new NamespacedKey(this, typ.toLowerCase(Locale.ROOT)));
        it.setItemMeta(meta);
        return it;
    }

    private ItemStack fragment(Moc m) {
        List<Component> opis = new ArrayList<>();
        opis.add(tekst("Fragment Boskiego Dysku", NamedTextColor.DARK_GRAY));
        opis.add(Component.empty());
        opis.add(pogrubiony("\u00bb " + m.umiejetnosc, m.kolor));
        opis.add(tekst(m.opis, NamedTextColor.GRAY));
        opis.add(Component.empty());
        for (String d : m.detale) {
            String[] czesci = d.split("\\|", 2);
            opis.add(etykieta(czesci[0], czesci[1], NamedTextColor.WHITE));
        }
        opis.add(etykieta("Odnowienie", m.cooldown + " s", NamedTextColor.YELLOW));
        opis.add(Component.empty());
        opis.add(pogrubiony("PPM", NamedTextColor.YELLOW)
                .append(Component.text(" \u2014 u\u017cyj umiej\u0119tno\u015bci", NamedTextColor.GRAY)));
        opis.add(Component.empty());
        opis.add(tekst("Po\u0142\u0105cz 4 fragmenty w Boski Dysk", NamedTextColor.DARK_RED));
        return this.item(m.material, m.name(), Component.text(m.nazwa, m.kolor).decorate(TextDecoration.BOLD), opis);
    }

    private ItemStack dysk() {
        TextColor fiolet = NamedTextColor.RED;
        List<Component> opis = new ArrayList<>();
        opis.add(pogrubiony("LEGENDARNY ARTEFAKT", NamedTextColor.DARK_RED));
        opis.add(Component.empty());
        opis.add(pogrubiony("\u00bb PPM \u2014 Rzut Dysku", fiolet));
        opis.add(tekst("Dysk leci przed siebie. Trafiony wr\u00f3g", NamedTextColor.GRAY));
        opis.add(tekst("zostaje zasypany seri\u0105 5 dysk\u00f3w.", NamedTextColor.GRAY));
        opis.add(etykieta("Obra\u017cenia", "5 \u00d7 4 \u2764", NamedTextColor.RED));
        opis.add(etykieta("Odnowienie", "5 s", NamedTextColor.YELLOW));
        opis.add(Component.empty());
        opis.add(pogrubiony("\u00bb Shift + PPM \u2014 Lot", fiolet));
        opis.add(tekst("Wzbijasz si\u0119 w g\u00f3r\u0119 i latasz przez 5 s.", NamedTextColor.GRAY));
        opis.add(tekst("PPM w locie miota ma\u0142e dyski z", NamedTextColor.GRAY));
        opis.add(tekst("losowym efektem (l\u00f3d, ogie\u0144, o\u015blepienie).", NamedTextColor.GRAY));
        opis.add(etykieta("Odnowienie lotu", "30 s", NamedTextColor.YELLOW));
        opis.add(Component.empty());
        opis.add(tekst("Stworzony z czterech fragment\u00f3w mocy.", NamedTextColor.DARK_RED));
        return this.item(Material.NETHER_STAR, "DYSK", gradient("Boski Dysk", 0xFF3B3B, 0x9A0000, true), opis);
    }

    // ------------------------------------------------------------------
    //  POMOCNICZE (CZASTKI)
    // ------------------------------------------------------------------

    private void pyl(Location l, Color kolor, float rozmiar, int ile, double dx, double dy, double dz) {
        l.getWorld().spawnParticle(Particle.DUST, l, ile, dx, dy, dz, 0.0, new Particle.DustOptions(kolor, rozmiar));
    }

    private void przejscie(Location l, Color od, Color doKoloru, float rozmiar, int ile, double dx, double dy, double dz) {
        l.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, l, ile, dx, dy, dz, 0.0,
                new Particle.DustTransition(od, doKoloru, rozmiar));
    }

    private void cz(Location l, Particle rodzaj, int ile, double dx, double dy, double dz, double predkosc) {
        l.getWorld().spawnParticle(rodzaj, l, ile, dx, dy, dz, predkosc);
    }

    private void pierscien(Location srodek, double r, int punkty, Consumer<Location> rys) {
        for (int i = 0; i < punkty; i++) {
            double a = Math.PI * 2 * i / punkty;
            rys.accept(srodek.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r));
        }
    }

    /** Rozszerzajaca sie fala (pierscien), rysowana co tick. */
    private void fala(final Location srodek, final int czas, final double krok, final Consumer<Location> rys) {
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (t >= czas) {
                    cancel();
                    return;
                }
                t++;
                double r = t * krok;
                pierscien(srodek, r, (int) (14 + r * 9), rys);
            }
        }.runTaskTimer(this, 0L, 1L);
    }

    /** Podwojna spirala wznoszaca sie w gore. */
    private void spirala(final Location s, final double r, final double wysokosc, final int czas, final Consumer<Location> rys) {
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (t >= czas) {
                    cancel();
                    return;
                }
                for (int ramie = 0; ramie < 2; ramie++) {
                    for (int krok = 0; krok < 2; krok++) {
                        double a = (t + krok * 0.5) * 0.6 + ramie * Math.PI;
                        double y = wysokosc * (t + krok * 0.5) / czas;
                        rys.accept(s.clone().add(Math.cos(a) * r, y, Math.sin(a) * r));
                    }
                }
                t++;
            }
        }.runTaskTimer(this, 0L, 1L);
    }

    private void aktywacja(Player p, String nazwa, TextColor kolor) {
        p.sendActionBar(Component.text("\u00bb " + nazwa + " \u00ab", kolor).decorate(TextDecoration.BOLD));
    }

    // ------------------------------------------------------------------
    //  UZYCIE
    // ------------------------------------------------------------------

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack it = e.getItem();
        if (it == null || !it.hasItemMeta()) {
            return;
        }
        ItemMeta meta = it.getItemMeta();
        String typ = meta.getPersistentDataContainer().get(this.typKey, PersistentDataType.STRING);
        if (typ == null) {
            return;
        }
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (!typ.equals("DYSK")) {
            this.uzyj(p, Moc.valueOf(typ));
        } else if (this.lot.contains(p.getUniqueId())) {
            if (this.gotowe(p, "maly", 500L)) {
                this.maly(p);
            }
        } else if (p.isSneaking()) {
            if (this.gotowe(p, "lot", 30000L)) {
                this.lot(p);
            }
        } else if (this.gotowe(p, "rzut", 5000L)) {
            this.rzut(p, this::combo, CZERWONY, CIEMNY_CZERWONY);
        }
    }

    private boolean gotowe(Player p, String nazwa, long ms) {
        String klucz = p.getUniqueId() + ":" + nazwa;
        long teraz = System.currentTimeMillis();
        long koniec = this.cooldowny.getOrDefault(klucz, 0L);
        if (teraz < koniec) {
            p.sendActionBar(Component.text("Odnowienie: " + ((koniec - teraz) / 1000L + 1L) + " s", NamedTextColor.RED));
            return false;
        }
        this.cooldowny.put(klucz, teraz + ms);
        return true;
    }

    private List<LivingEntity> wrogowie(Player p, double r) {
        return p.getNearbyEntities(r, r, r).stream()
                .filter(x -> x instanceof LivingEntity && !(x instanceof ArmorStand))
                .filter(x -> {
                    if (x instanceof Player g) {
                        return g.getGameMode() != GameMode.CREATIVE && g.getGameMode() != GameMode.SPECTATOR;
                    }
                    return true;
                })
                .map(x -> (LivingEntity) x)
                .toList();
    }

    private void uzyj(Player p, Moc m) {
        if (m == Moc.WIATR) {
            this.wiatr(p);
            return;
        }
        if (!this.gotowe(p, m.name(), (long) m.cooldown * 1000L)) {
            return;
        }
        switch (m) {
            case PIEKLO -> {
                aktywacja(p, m.umiejetnosc, m.kolor);
                efektPiekla(p);
                this.wrogowie(p, 6.0).forEach(w -> this.ogien(p, w));
            }
            case MROZ -> {
                aktywacja(p, m.umiejetnosc, m.kolor);
                efektMrozu(p);
                this.wrogowie(p, 6.0).forEach(w -> this.zamroz(p, w));
            }
            case WSCHOD -> {
                aktywacja(p, m.umiejetnosc, m.kolor);
                efektWschodu(p);
                this.wrogowie(p, 8.0).forEach(this::oslep);
            }
            default -> {
            }
        }
        p.playSound(p.getLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, 1.0f, 1.2f);
    }

    // ------------------------------------------------------------------
    //  EFEKTY FRAGMENTOW
    // ------------------------------------------------------------------

    private void efektPiekla(Player p) {
        Location s = p.getLocation().add(0, 0.2, 0);
        World w = s.getWorld();
        w.playSound(s, Sound.ENTITY_BLAZE_SHOOT, 1.2f, 0.6f);
        w.playSound(s, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.2f);
        cz(s.clone().add(0, 1, 0), Particle.EXPLOSION_EMITTER, 1, 0, 0, 0, 0);
        cz(s.clone().add(0, 1, 0), Particle.FLAME, 120, 0.4, 0.6, 0.4, 0.25);
        fala(s, 12, 0.55, r -> {
            cz(r, Particle.FLAME, 1, 0.05, 0.15, 0.05, 0.02);
            przejscie(r, Color.fromRGB(255, 150, 0), Color.fromRGB(140, 0, 0), 1.6f, 1, 0.1, 0.1, 0.1);
            if (ThreadLocalRandom.current().nextInt(8) == 0) {
                cz(r.clone().add(0, 0.3, 0), Particle.LAVA, 1, 0, 0, 0, 0);
            }
        });
        spirala(s, 1.3, 4.0, 14, r -> {
            cz(r, Particle.FLAME, 1, 0.02, 0.02, 0.02, 0.01);
            cz(r, Particle.SOUL_FIRE_FLAME, 1, 0.02, 0.02, 0.02, 0.01);
        });
    }

    private void efektMrozu(Player p) {
        Location s = p.getLocation().add(0, 0.2, 0);
        World w = s.getWorld();
        w.playSound(s, Sound.BLOCK_GLASS_BREAK, 1.0f, 0.7f);
        w.playSound(s, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.2f, 0.8f);
        cz(s.clone().add(0, 1, 0), Particle.SNOWFLAKE, 100, 0.5, 0.8, 0.5, 0.15);
        fala(s, 12, 0.5, r -> {
            cz(r, Particle.SNOWFLAKE, 1, 0.05, 0.1, 0.05, 0.01);
            przejscie(r, Color.fromRGB(180, 240, 255), Color.fromRGB(60, 130, 255), 1.4f, 1, 0.1, 0.05, 0.1);
        });
        spirala(s, 1.2, 3.5, 14, r -> {
            cz(r, Particle.SNOWFLAKE, 1, 0.02, 0.02, 0.02, 0.0);
            pyl(r, Color.fromRGB(150, 220, 255), 1.2f, 1, 0.02, 0.02, 0.02);
        });
    }

    private void efektWschodu(Player p) {
        Location s = p.getLocation().add(0, 0.2, 0);
        World w = s.getWorld();
        w.playSound(s, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.2f, 1.0f);
        w.playSound(s, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, 1.6f);
        cz(s.clone().add(0, 1.5, 0), Particle.FIREWORK, 60, 0.3, 0.5, 0.3, 0.2);
        fala(s, 14, 0.58, r -> {
            pyl(r, Color.fromRGB(255, 215, 0), 1.7f, 1, 0.1, 0.1, 0.1);
            cz(r, Particle.END_ROD, 1, 0.05, 0.2, 0.05, 0.02);
        });
        spirala(s, 1.5, 4.5, 14, r -> {
            przejscie(r, Color.fromRGB(255, 240, 150), Color.fromRGB(255, 150, 0), 1.3f, 1, 0.02, 0.02, 0.02);
            cz(r, Particle.END_ROD, 1, 0.0, 0.0, 0.0, 0.0);
        });
    }

    private void wiatr(final Player p) {
        final UUID id = p.getUniqueId();
        int n = this.dashe.getOrDefault(id, 0);
        if (n == 0 && !this.gotowe(p, "WIATR", 15000L)) {
            return;
        }
        this.bezUpadku.add(id);
        Location l = p.getLocation();
        pierscien(l.clone().add(0, 0.1, 0), 0.9, 22, r -> cz(r, Particle.CLOUD, 1, 0, 0.05, 0, 0.08));
        spirala(l, 0.8, 2.5, 10, r -> cz(r, Particle.END_ROD, 1, 0, 0, 0, 0));
        cz(l, Particle.CLOUD, 25, 0.4, 0.2, 0.4, 0.05);
        p.getWorld().playSound(l, Sound.ENTITY_ENDER_DRAGON_FLAP, 1.0f, 1.4f);
        if (n < 3) {
            this.dashe.put(id, n + 1);
            aktywacja(p, "Podmuch " + (n + 1) + "/3", NamedTextColor.WHITE);
            p.setVelocity(p.getLocation().getDirection().setY(0).multiply(0.3).setY(1.0));
            return;
        }
        if (this.slam.contains(id)) {
            return;
        }
        this.slam.add(id);
        aktywacja(p, "Uderzenie z nieba", NamedTextColor.WHITE);
        new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead() || this.t++ > 100) {
                    this.koniec();
                    return;
                }
                if (this.t > 2 && p.isOnGround()) {
                    Location l2 = p.getLocation();
                    cz(l2.clone().add(0, 0.5, 0), Particle.EXPLOSION_EMITTER, 1, 0, 0, 0, 0);
                    p.getWorld().playSound(l2, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 0.8f);
                    fala(l2.clone().add(0, 0.2, 0), 9, 0.55, r -> {
                        cz(r, Particle.CLOUD, 1, 0.05, 0.1, 0.05, 0.12);
                        cz(r, Particle.ELECTRIC_SPARK, 1, 0.05, 0.1, 0.05, 0.1);
                    });
                    wrogowie(p, 4.0).forEach(w -> w.damage(10.0, p));
                    this.koniec();
                } else {
                    Location l2 = p.getLocation();
                    cz(l2, Particle.CLOUD, 4, 0.3, 0.5, 0.3, 0.02);
                    pyl(l2, Color.fromRGB(220, 240, 255), 1.5f, 3, 0.3, 0.6, 0.3);
                    p.setVelocity(new Vector(0.0, -2.5, 0.0));
                }
            }

            void koniec() {
                dashe.remove(id);
                slam.remove(id);
                this.cancel();
            }
        }.runTaskTimer(this, 0L, 1L);
    }

    private void ogien(Player p, LivingEntity w) {
        Vector v = w.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
        if (v.lengthSquared() > 0.01) {
            v.normalize();
        }
        Location cel = w.getLocation().add(0, 1, 0);
        cz(cel, Particle.FLAME, 30, 0.3, 0.6, 0.3, 0.08);
        cz(cel, Particle.LAVA, 6, 0.3, 0.5, 0.3, 0.0);
        w.damage(6.0, p);
        w.setFireTicks(60);
        w.setVelocity(v.multiply(1.1).setY(1.0));
    }

    private void oslep(LivingEntity w) {
        w.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 100, 0));
        Location oczy = w.getEyeLocation();
        pyl(oczy, Color.fromRGB(255, 215, 0), 1.6f, 25, 0.4, 0.4, 0.4);
        cz(oczy, Particle.END_ROD, 20, 0.3, 0.3, 0.3, 0.1);
        if (w instanceof Mob m) {
            m.setTarget(null);
        }
    }

    private void zamroz(final Player p, final LivingEntity w) {
        if (!this.zamrozeni.add(w.getUniqueId())) {
            return;
        }
        final Location stop = w.getLocation();
        cz(stop.clone().add(0, 1, 0), Particle.SNOWFLAKE, 50, 0.5, 0.8, 0.5, 0.08);
        final BlockDisplay lod = w.getWorld().spawn(new Location(w.getWorld(), stop.getX(), stop.getY(), stop.getZ()), BlockDisplay.class, d -> {
            d.setBlock(Material.ICE.createBlockData());
            d.setPersistent(false);
            d.setTransformation(new Transformation(new Vector3f(-0.6f, 0.0f, -0.6f), new Quaternionf(), new Vector3f(1.2f, 2.2f, 1.2f), new Quaternionf()));
        });
        new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                if (this.t++ >= 80 || !w.isValid() || w.isDead()) {
                    Location k = lod.getLocation().add(0, 1, 0);
                    cz(k, Particle.SNOWFLAKE, 70, 0.6, 0.9, 0.6, 0.15);
                    pyl(k, Color.fromRGB(170, 230, 255), 1.6f, 30, 0.6, 0.9, 0.6);
                    k.getWorld().playSound(k, Sound.BLOCK_GLASS_BREAK, 1.0f, 1.0f);
                    lod.remove();
                    zamrozeni.remove(w.getUniqueId());
                    this.cancel();
                    return;
                }
                Location l = stop.clone();
                l.setRotation(w.getLocation().getYaw(), w.getLocation().getPitch());
                w.teleport(l);
                w.setFreezeTicks(w.getMaxFreezeTicks());
                if (this.t % 4 == 0) {
                    cz(stop.clone().add(0, 1, 0), Particle.SNOWFLAKE, 3, 0.4, 0.8, 0.4, 0.01);
                }
                if (this.t % 20 == 0) {
                    w.damage(2.0, p);
                }
            }
        }.runTaskTimer(this, 0L, 1L);
    }

    // ------------------------------------------------------------------
    //  DYSK
    // ------------------------------------------------------------------

    private void obroc(ItemDisplay d, float kat, float skala) {
        d.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateZ(kat), new Vector3f(skala, skala, skala), new Quaternionf()));
    }

    private void rzut(final Player p, final BiConsumer<Player, LivingEntity> trafienie, final Color kolorA, final Color kolorB) {
        final Location start = p.getEyeLocation();
        final Vector krok = start.getDirection().multiply(2);
        final ItemDisplay d = start.getWorld().spawn(start, ItemDisplay.class, x -> {
            x.setItemStack(this.dysk());
            x.setBillboard(Display.Billboard.CENTER);
            x.setPersistent(false);
            x.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1.4f, 1.4f, 1.4f), new Quaternionf()));
        });
        new BukkitRunnable() {
            final Location l = start.clone();
            int t;

            @Override
            public void run() {
                RayTraceResult r = this.l.getWorld().rayTrace(this.l, krok, 2.0, FluidCollisionMode.NEVER, true, 0.5, x -> {
                    if (!(x instanceof LivingEntity) || x instanceof ArmorStand || x.equals(p)) {
                        return false;
                    }
                    if (x instanceof Player g) {
                        return g.getGameMode() != GameMode.CREATIVE && g.getGameMode() != GameMode.SPECTATOR;
                    }
                    return true;
                });
                if (r != null || this.t++ >= 15) {
                    Location koniec = (r != null && r.getHitPosition() != null)
                            ? r.getHitPosition().toLocation(this.l.getWorld())
                            : this.l.clone();
                    pyl(koniec, CZERWONY, 2.0f, 25, 0.3, 0.3, 0.3);
                    przejscie(koniec, kolorA, kolorB, 1.8f, 25, 0.4, 0.4, 0.4);
                    Entity trafiony = r == null ? null : r.getHitEntity();
                    if (trafiony instanceof LivingEntity w) {
                        koniec.getWorld().playSound(koniec, Sound.ITEM_TRIDENT_HIT, 1.0f, 1.3f);
                        trafienie.accept(p, w);
                    }
                    d.remove();
                    this.cancel();
                    return;
                }
                Location poprzednia = this.l.clone();
                d.teleport(this.l.add(krok));
                obroc(d, this.t * 0.8f, 1.4f);
                for (double i = 0.0; i <= 1.0; i += 0.2) {
                    Location pt = poprzednia.clone().add(krok.clone().multiply(i));
                    przejscie(pt, kolorA, kolorB, 1.3f, 1, 0.06, 0.06, 0.06);
                }
                pyl(this.l, CZERWONY, 1.0f, 2, 0.1, 0.1, 0.1);
            }
        }.runTaskTimer(this, 0L, 1L);
        p.playSound(start, Sound.ITEM_TRIDENT_THROW, 1.0f, 1.4f);
    }

    /** Seria 5 fizycznych, czerwonych dyskow lecacych w przeciwnika. */
    private void combo(final Player p, final LivingEntity w) {
        Location cel = w.getLocation().add(0, 0.1, 0);
        pierscien(cel, 1.0, 24, r -> pyl(r, CZERWONY, 1.5f, 1, 0.0, 0.0, 0.0));
        w.getWorld().playSound(cel, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.6f);
        new BukkitRunnable() {
            int n;

            @Override
            public void run() {
                if (!w.isValid() || w.isDead() || this.n >= 5) {
                    this.cancel();
                    return;
                }
                this.n++;
                czerwonyDysk(p, w);
            }
        }.runTaskTimer(this, 0L, 4L);
    }

    private void czerwonyDysk(final Player p, final LivingEntity w) {
        ThreadLocalRandom los = ThreadLocalRandom.current();
        Vector kierunek = new Vector(los.nextDouble(-1.0, 1.0), los.nextDouble(0.1, 0.9), los.nextDouble(-1.0, 1.0));
        if (kierunek.lengthSquared() < 0.01) {
            kierunek = new Vector(1.0, 0.5, 0.0);
        }
        kierunek.normalize().multiply(6);
        final Location start = w.getLocation().add(0, 1, 0).add(kierunek);
        final ItemDisplay d = start.getWorld().spawn(start, ItemDisplay.class, x -> {
            x.setItemStack(this.dysk());
            x.setBillboard(Display.Billboard.CENTER);
            x.setPersistent(false);
            x.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1.4f, 1.4f, 1.4f), new Quaternionf()));
        });
        start.getWorld().playSound(start, Sound.ITEM_TRIDENT_THROW, 1.0f, 1.6f);
        new BukkitRunnable() {
            final Location poz = start.clone();
            int t;

            @Override
            public void run() {
                if (!w.isValid() || w.isDead() || this.t++ > 40) {
                    d.remove();
                    this.cancel();
                    return;
                }
                Location cel = w.getLocation().add(0, w.getHeight() / 2.0, 0);
                Vector doCelu = cel.toVector().subtract(this.poz.toVector());
                double dystans = doCelu.length();
                if (dystans < 1.0) {
                    pyl(cel, CZERWONY, 2.0f, 35, 0.4, 0.5, 0.4);
                    przejscie(cel, CZERWONY, CIEMNY_CZERWONY, 1.8f, 20, 0.5, 0.6, 0.5);
                    cz(cel, Particle.CRIT, 15, 0.3, 0.4, 0.3, 0.3);
                    w.getWorld().playSound(cel, Sound.ITEM_TRIDENT_HIT, 1.0f, 1.5f);
                    w.getWorld().playSound(cel, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 0.9f);
                    w.setNoDamageTicks(0);
                    w.damage(8.0, p);
                    d.remove();
                    this.cancel();
                    return;
                }
                Vector krok = doCelu.normalize().multiply(Math.min(1.4, dystans));
                Location poprzednia = this.poz.clone();
                this.poz.add(krok);
                d.teleport(this.poz);
                obroc(d, this.t * 0.9f, 1.4f);
                for (double i = 0.0; i <= 1.0; i += 0.2) {
                    Location pt = poprzednia.clone().add(krok.clone().multiply(i));
                    pyl(pt, CZERWONY, 1.5f, 1, 0.04, 0.04, 0.04);
                    przejscie(pt, CZERWONY, CIEMNY_CZERWONY, 1.1f, 1, 0.15, 0.15, 0.15);
                }
            }
        }.runTaskTimer(this, 0L, 1L);
    }

    private void maly(Player p) {
        this.rzut(p, (g, w) -> {
            w.damage(4.0, g);
            switch (ThreadLocalRandom.current().nextInt(6)) {
                case 0 -> this.zamroz(g, w);
                case 1 -> this.ogien(g, w);
                case 2 -> this.oslep(w);
                default -> {
                }
            }
        }, CZERWONY, CIEMNY_CZERWONY);
    }

    // ------------------------------------------------------------------
    //  LOT
    // ------------------------------------------------------------------

    private void skrzydla(Player p) {
        Location l = p.getLocation();
        double yaw = Math.toRadians(l.getYaw());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double rx = -Math.cos(yaw);
        double rz = -Math.sin(yaw);
        for (int bok = -1; bok <= 1; bok += 2) {
            for (double s = 0.0; s <= 1.0; s += 0.1) {
                double wyk = 0.3 + s * 1.8;
                double tyl = 0.35 + s * 0.4;
                double y = 1.4 + Math.sin(s * Math.PI * 0.9) * 0.7 - s * 0.3;
                Location pt = l.clone().add(rx * bok * wyk - fx * tyl, y, rz * bok * wyk - fz * tyl);
                przejscie(pt, CZERWONY, CIEMNY_CZERWONY, 1.1f, 1, 0.0, 0.0, 0.0);
                if (s >= 0.95) {
                    pyl(pt, CZERWONY, 1.8f, 2, 0.0, 0.0, 0.0);
                }
            }
        }
    }

    private void lot(final Player p) {
        final UUID id = p.getUniqueId();
        this.lot.add(id);
        this.bezUpadku.add(id);
        aktywacja(p, "Lot Boskiego Dysku", NamedTextColor.RED);
        Location s = p.getLocation();
        s.getWorld().playSound(s, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.2f, 0.8f);
        cz(s, Particle.EXPLOSION_EMITTER, 1, 0, 0, 0, 0);
        fala(s.clone().add(0, 0.2, 0), 8, 0.5, r -> {
            przejscie(r, CZERWONY, CIEMNY_CZERWONY, 1.5f, 1, 0.05, 0.05, 0.05);
            pyl(r, CZERWONY, 1.2f, 1, 0.05, 0.1, 0.05);
        });
        p.setVelocity(new Vector(0.0, 1.9, 0.0));
        new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                if (!lot.contains(id)) {
                    this.cancel();
                    return;
                }
                ++this.t;
                if (this.t == 18) {
                    p.setAllowFlight(true);
                    p.setFlying(true);
                }
                Location l = p.getLocation();
                pyl(l.clone().add(0, 0.3, 0), CZERWONY, 1.2f, 3, 0.2, 0.1, 0.2);
                if (this.t % 2 == 0) {
                    skrzydla(p);
                }
                if (this.t >= 118 || p.isDead()) {
                    koniecLotu(p);
                    this.cancel();
                }
            }
        }.runTaskTimer(this, 0L, 1L);
    }

    private void koniecLotu(Player p) {
        if (!this.lot.remove(p.getUniqueId())) {
            return;
        }
        Location l = p.getLocation().add(0, 1, 0);
        pyl(l, CZERWONY, 2.0f, 40, 0.4, 0.6, 0.4);
        przejscie(l, CZERWONY, CIEMNY_CZERWONY, 1.6f, 25, 0.5, 0.6, 0.5);
        if (p.getGameMode() != GameMode.CREATIVE && p.getGameMode() != GameMode.SPECTATOR) {
            p.setFlying(false);
            p.setAllowFlight(false);
            this.efekt(p, PotionEffectType.SLOW_FALLING, 6, 0);
        }
    }

    private void efekt(Player p, PotionEffectType typ, int sekundy, int poziom) {
        p.addPotionEffect(new PotionEffect(typ, sekundy * 20, poziom));
    }

    @EventHandler
    public void onUpadek(EntityDamageEvent e) {
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && this.bezUpadku.remove(e.getEntity().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        this.koniecLotu(e.getPlayer());
        this.dashe.remove(e.getPlayer().getUniqueId());
    }

    @Override
    public void onDisable() {
        Bukkit.getOnlinePlayers().forEach(this::koniecLotu);
    }

    private void rozrzuc(World w, Location srodek) {
        ThreadLocalRandom los = ThreadLocalRandom.current();
        for (Moc m : Moc.values()) {
            int x = srodek.getBlockX() + los.nextInt(-2000, 2001);
            int z = srodek.getBlockZ() + los.nextInt(-2000, 2001);
            Location l = w.getHighestBlockAt(x, z).getLocation().add(0.5, 1.0, 0.5);
            Item i = w.dropItem(l, this.fragment(m));
            i.setUnlimitedLifetime(true);
            i.setInvulnerable(true);
            i.setGlowing(true);
            this.getLogger().info(m.nazwa + ": " + x + " " + l.getBlockY() + " " + z);
        }
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        Recipe recipe = e.getRecipe();
        if (recipe instanceof Keyed k && k.getKey().equals(this.recepturaKey)) {
            return;
        }
        for (ItemStack it : e.getInventory().getMatrix()) {
            if (it == null || !it.hasItemMeta() || !it.getItemMeta().getPersistentDataContainer().has(this.typKey)) {
                continue;
            }
            e.getInventory().setResult(null);
            return;
        }
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] args) {
        if (args.length < 1) {
            return false;
        }
        if (args[0].equalsIgnoreCase("rozrzuc")) {
            World w = s instanceof Player pl ? pl.getWorld() : Bukkit.getWorlds().getFirst();
            this.rozrzuc(w, w.getSpawnLocation());
            s.sendMessage("Fragmenty rozrzucone, koordynaty s\u0105 w konsoli.");
            return true;
        }
        Player cel = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : (s instanceof Player pl2 ? pl2 : null);
        if (cel == null) {
            s.sendMessage("Nie ma takiego gracza.");
            return true;
        }
        ItemStack it;
        if (args[0].equalsIgnoreCase("dysk")) {
            it = this.dysk();
        } else {
            try {
                it = this.fragment(Moc.valueOf(args[0].toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }
        cel.getInventory().addItem(it);
        return true;
    }

    enum Moc {
        WIATR("Fragment Wiatru", Material.FEATHER, NamedTextColor.WHITE, 15,
                "Podmuch Wiatru",
                "Trzy skoki w g\u00f3r\u0119, a czwarty klik to uderzenie z nieba.",
                "Skoki|3 dashe w g\u00f3r\u0119",
                "Uderzenie|5 \u2764 w promieniu 4 blok\u00f3w",
                "Upadek|bez obra\u017ce\u0144"),
        PIEKLO("Fragment Piek\u0142a", Material.BLAZE_POWDER, NamedTextColor.RED, 15,
                "Fala Piek\u0142a",
                "Fala ognia odrzuca i podpala pobliskich wrog\u00f3w.",
                "Zasi\u0119g|6 blok\u00f3w",
                "Obra\u017cenia|3 \u2764 + podpalenie 3 s"),
        MROZ("Fragment Mrozu", Material.PRISMARINE_SHARD, NamedTextColor.AQUA, 20,
                "Lodowy U\u015bcisk",
                "Zamra\u017ca wrog\u00f3w w bry\u0142ach lodu.",
                "Zasi\u0119g|6 blok\u00f3w",
                "Zamro\u017cenie|4 s",
                "Obra\u017cenia|1 \u2764 co sekund\u0119"),
        WSCHOD("Fragment Wschodu", Material.GOLD_NUGGET, NamedTextColor.GOLD, 20,
                "Blask Wschodu",
                "O\u015blepia wrog\u00f3w i zrywa ich cel.",
                "Zasi\u0119g|8 blok\u00f3w",
                "O\u015blepienie|5 s");

        final String nazwa;
        final Material material;
        final NamedTextColor kolor;
        final int cooldown;
        final String umiejetnosc;
        final String opis;
        final String[] detale;

        Moc(String nazwa, Material material, NamedTextColor kolor, int cooldown, String umiejetnosc, String opis, String... detale) {
            this.nazwa = nazwa;
            this.material = material;
            this.kolor = kolor;
            this.cooldown = cooldown;
            this.umiejetnosc = umiejetnosc;
            this.opis = opis;
            this.detale = detale;
        }
    }
}
