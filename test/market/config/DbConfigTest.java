package market.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DbConfigTest {
  @TempDir Path dir;

  @Test
  void loadsDefaultsAndUrl() throws IOException {
    Path f = dir.resolve("db.properties");
    Files.writeString(f, "");
    DbConfig cfg = DbConfig.load(f);
    assertEquals("localhost", cfg.host());
    assertEquals(3306, cfg.port());
    assertEquals("root", cfg.user());
    assertEquals("shop_db", cfg.database());
    assertTrue(cfg.databaseUrl().startsWith("jdbc:mysql://localhost:3306/shop_db?"));
    assertTrue(cfg.databaseUrl().contains("serverTimezone=Asia/Seoul"));
    assertTrue(cfg.serverUrl().startsWith("jdbc:mysql://localhost:3306/?"));
  }

  @Test
  void missingFileGivesDefaults() {
    DbConfig cfg = DbConfig.load(dir.resolve("none.properties"));
    assertEquals("shop_db", cfg.database());
  }

  @Test
  void roundTrip() {
    Path f = dir.resolve("db.properties");
    DbConfig a = new DbConfig("db.example", 3307, "admin", "p=w d#", "shop_x");
    a.save(f);
    assertEquals(a, DbConfig.load(f));
  }
}
