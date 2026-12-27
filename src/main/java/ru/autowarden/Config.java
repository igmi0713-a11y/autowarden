package ru.autowarden;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/autowarden-v2.json. Форматы команд и регулярки правятся прямо в файле. */
public class Config {
    public String storageAnarchy = "";
    public String lootAnarchy = "";
    public int chestLimit = 3;
    public String wardenHome = "warden";
    public String invisSign = "инвиз";
    public String lootSign = "лут";

    public String storageHome = "";                 // пусто = сундуки склада рядом с точкой входа
    public String anarchyCommand = "an%s";          // без "/"; для "/an 210" поставь "an %s"
    public String homeCommand = "home %s";
    public String combatRegex = "(?i)(вы в режиме боя|вы вступили в (pvp|пвп)|режим (pvp|пвп))";
    public String ignoreRegex = "(?i)ключ\\s+испытани";
    public int pvpSeconds = 30;
    public int scanChunks = 4;
    public boolean fleeWarden = true;
    public int maxClimb = 4;          // на сколько блоков выше /home можно подниматься
    public int zoneRadius = 112;      // радиус арены от /home
    public boolean nameTags, itemEsp, boxEsp, outlineEsp;
    public int boxColor = 0x3AA0FF;
    public int outlineColor = 0xFF4060;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("killua.json");
    }

    public static Config load() {
        try {
            Path from = Files.exists(file()) ? file() : file().resolveSibling("autowarden-v2.json");  // старые настройки
            if (Files.exists(from)) {
                Config c = GSON.fromJson(Files.readString(from), Config.class);
                if (c != null) return c;
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("[AutoWarden] конфиг не прочитан: " + e);
            return new Config();
        }
        Config c = new Config();
        c.save();
        return c;
    }

    public void save() {
        try {
            Files.writeString(file(), GSON.toJson(this));
        } catch (IOException e) {
            System.err.println("[AutoWarden] конфиг не сохранён: " + e);
        }
    }
}
