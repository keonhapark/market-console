package market.tools;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import market.config.DbConfig;

/**
 * DB의 information_schema를 읽어 Mermaid {@code erDiagram}을 만듭니다.
 *
 * <p>테이블마다 열, 자료형, PK/FK/UK를 적고, 외래키마다 참조되는 쪽이 하나, 외래키 쪽이 여럿인 관계(<code>||--o&#123;</code>)를 그립니다.
 * 외래키 열이 NULL을 허용하면 관계 이름에 적습니다. {@code products}는 기존 과제 코드가 만든 열과 이번에 추가한 열을 열 설명으로 구분합니다.
 *
 * <p>사용법: {@code java -cp out/tools:out/main:lib/* market.tools.ErdGenerator docs/erd.mmd
 * [db.properties]}. 접속 정보는 지정한 파일(기본 db.properties)에서 읽고, 비밀번호는 출력하지 않습니다.
 */
public final class ErdGenerator {
  /** 기존 과제 코드(legacy/LAB02_ShoppingMallManagement.java)가 만든 products 열입니다. */
  static final Set<String> ORIGINAL_PRODUCT_COLUMNS =
      Set.of("id", "name", "description", "price", "stock");

  private static final String COLUMNS_SQL =
      "SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE, COLUMN_TYPE, COLUMN_KEY, IS_NULLABLE"
          + " FROM information_schema.COLUMNS c"
          + " WHERE TABLE_SCHEMA = ? AND EXISTS (SELECT 1 FROM information_schema.TABLES t"
          + " WHERE t.TABLE_SCHEMA = c.TABLE_SCHEMA AND t.TABLE_NAME = c.TABLE_NAME"
          + " AND t.TABLE_TYPE = 'BASE TABLE')"
          + " ORDER BY TABLE_NAME, ORDINAL_POSITION";

  private static final String FK_SQL =
      "SELECT TABLE_NAME, COLUMN_NAME, REFERENCED_TABLE_NAME"
          + " FROM information_schema.KEY_COLUMN_USAGE"
          + " WHERE TABLE_SCHEMA = ? AND REFERENCED_TABLE_NAME IS NOT NULL"
          + " ORDER BY REFERENCED_TABLE_NAME, TABLE_NAME, COLUMN_NAME";

  private record Column(
      String name, String dataType, String columnType, String columnKey, boolean nullable) {}

  private record ForeignKey(String table, String column, String referenced) {}

  private ErdGenerator() {}

  /**
   * ERD 파일을 만듭니다.
   *
   * @param args [0] 출력 경로, [1] 접속 설정 파일(생략하면 db.properties)
   * @throws IOException 파일 쓰기 실패
   * @throws SQLException DB 조회 실패
   */
  public static void main(String[] args) throws IOException, SQLException {
    if (args.length < 1 || args.length > 2) {
      throw new IllegalArgumentException("사용법: ErdGenerator <출력 경로> [db.properties]");
    }
    DbConfig cfg = DbConfig.load(Path.of(args.length == 2 ? args[1] : "db.properties"));
    try (Connection c =
        DriverManager.getConnection(cfg.databaseUrl(), cfg.user(), cfg.password())) {
      write(c, cfg.database(), Path.of(args[0]));
    }
  }

  /**
   * 스키마 하나의 ERD를 읽어 UTF-8 파일로 저장합니다.
   *
   * @param c 연결
   * @param schema 읽을 DB 이름
   * @param out 출력 파일 경로
   * @throws IOException 파일 쓰기 실패
   * @throws SQLException 조회 실패
   */
  public static void write(Connection c, String schema, Path out) throws IOException, SQLException {
    String erd = render(c, schema);
    if (out.getParent() != null) {
      Files.createDirectories(out.getParent());
    }
    Files.writeString(out, erd, StandardCharsets.UTF_8);
  }

  /**
   * 스키마 하나의 ERD를 Mermaid 문법으로 돌려줍니다.
   *
   * @param c 연결
   * @param schema 읽을 DB 이름
   * @return Mermaid erDiagram 본문
   * @throws SQLException 조회 실패
   */
  public static String render(Connection c, String schema) throws SQLException {
    Map<String, List<Column>> tables = new LinkedHashMap<>();
    try (PreparedStatement ps = c.prepareStatement(COLUMNS_SQL)) {
      ps.setString(1, schema);
      try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
          tables
              .computeIfAbsent(rs.getString(1), k -> new ArrayList<>())
              .add(
                  new Column(
                      rs.getString(2),
                      rs.getString(3),
                      rs.getString(4),
                      rs.getString(5),
                      "YES".equals(rs.getString(6))));
        }
      }
    }
    if (tables.isEmpty()) {
      throw new IllegalStateException("스키마에 테이블이 없습니다: " + schema);
    }
    List<ForeignKey> fks = new ArrayList<>();
    try (PreparedStatement ps = c.prepareStatement(FK_SQL)) {
      ps.setString(1, schema);
      try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
          fks.add(new ForeignKey(rs.getString(1), rs.getString(2), rs.getString(3)));
        }
      }
    }
    return format(tables, fks);
  }

  private static String format(Map<String, List<Column>> tables, List<ForeignKey> fks) {
    StringBuilder sb = new StringBuilder();
    sb.append("%% ErdGenerator가 information_schema에서 만든 파일입니다. 직접 고치지 않습니다.\n");
    sb.append("erDiagram\n");
    for (ForeignKey fk : fks) {
      String label = fk.column() + (isNullable(tables, fk) ? " (NULL 허용)" : "");
      sb.append("  ")
          .append(fk.referenced())
          .append(" ||--o{ ")
          .append(fk.table())
          .append(" : \"")
          .append(label)
          .append("\"\n");
    }
    for (Map.Entry<String, List<Column>> t : tables.entrySet()) {
      sb.append("  ").append(t.getKey()).append(" {\n");
      for (Column col : t.getValue()) {
        sb.append("    ").append(col.dataType()).append(' ').append(col.name());
        String keys = keys(col, isForeignKey(fks, t.getKey(), col.name()));
        if (!keys.isEmpty()) {
          sb.append(' ').append(keys);
        }
        String note = note(t.getKey(), col);
        if (!note.isEmpty()) {
          sb.append(" \"").append(note).append('"');
        }
        sb.append('\n');
      }
      sb.append("  }\n");
    }
    return sb.toString();
  }

  private static String keys(Column col, boolean fk) {
    List<String> list = new ArrayList<>();
    if ("PRI".equals(col.columnKey())) {
      list.add("PK");
    }
    if (fk) {
      list.add("FK");
    }
    if ("UNI".equals(col.columnKey())) {
      list.add("UK");
    }
    return String.join(",", list);
  }

  /** 자료형의 길이·정밀도·ENUM 값과 products 열의 출처를 열 설명으로 만듭니다. Mermaid 설명에 큰따옴표는 쓸 수 없어 작은따옴표로 바꿉니다. */
  private static String note(String table, Column col) {
    List<String> parts = new ArrayList<>();
    if (!col.columnType().equalsIgnoreCase(col.dataType())) {
      parts.add(col.columnType().toUpperCase(Locale.ROOT).replace('"', '\''));
    }
    if ("products".equals(table)) {
      parts.add(ORIGINAL_PRODUCT_COLUMNS.contains(col.name()) ? "기존 열" : "추가 열");
    }
    return String.join(", ", parts);
  }

  private static boolean isForeignKey(List<ForeignKey> fks, String table, String column) {
    for (ForeignKey fk : fks) {
      if (fk.table().equals(table) && fk.column().equals(column)) {
        return true;
      }
    }
    return false;
  }

  private static boolean isNullable(Map<String, List<Column>> tables, ForeignKey fk) {
    for (Column col : tables.getOrDefault(fk.table(), List.of())) {
      if (col.name().equals(fk.column())) {
        return col.nullable();
      }
    }
    return false;
  }
}
