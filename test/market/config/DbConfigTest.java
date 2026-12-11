package market.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import market.error.ValidationException;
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
    assertTrue(cfg.databaseUrl().contains("connectionTimeZone=%2B09:00"));
    assertTrue(cfg.serverUrl().startsWith("jdbc:mysql://localhost:3306/?"));
  }

  @Test
  void missingFileGivesDefaults() {
    DbConfig cfg = DbConfig.load(dir.resolve("none.properties"));
    assertEquals("shop_db", cfg.database());
  }

  @Test
  void toStringHidesPassword() {
    DbConfig cfg = new DbConfig("localhost", 3306, "root", "s3cret-pw", "shop_db");
    assertFalse(cfg.toString().contains("s3cret-pw"));
  }

  @Test
  void rejectsBadPortAndNames() throws IOException {
    Path f = dir.resolve("bad.properties");
    Files.writeString(f, "port=abc\n");
    assertEquals("port", assertThrows(ValidationException.class, () -> DbConfig.load(f)).field());
    assertThrows(
        ValidationException.class, () -> new DbConfig("localhost", 99999, "root", "", "shop_db"));
    assertThrows(
        ValidationException.class,
        () -> new DbConfig("localhost", 3306, "root", "", "shop_db?allowLoadLocalInfile=true"));
    assertThrows(ValidationException.class, () -> new DbConfig("a/b", 3306, "root", "", "shop_db"));
  }

  @Test
  void nullPasswordSavesAsEmpty() {
    Path f = dir.resolve("n.properties");
    new DbConfig("localhost", 3306, "root", null, "shop_db").save(f);
    assertEquals("", DbConfig.load(f).password());
  }

  @Test
  void roundTrip() {
    Path f = dir.resolve("db.properties");
    DbConfig a = new DbConfig("db.example", 3307, "admin", "p=w d#", "shop_x");
    a.save(f);
    assertEquals(a, DbConfig.load(f));
  }
}
