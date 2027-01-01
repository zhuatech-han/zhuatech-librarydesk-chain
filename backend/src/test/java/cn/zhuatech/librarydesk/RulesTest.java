package cn.zhuatech.librarydesk;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class RulesTest {
  @Test
  void isbn() {
    assertEquals("9780306406157", Book.isbn("978-0-30640615-7"));
    assertThrows(Problem.class, () -> Book.isbn("9780306406158"));
  }

  @Test
  void minimum() {
    assertEquals(150, Book.rent(1, 3, 50));
    assertEquals(150, Book.rent(3, 3, 50));
    assertEquals(200, Book.rent(4, 3, 50));
  }

  @Test
  void overdue() {
    var d = LocalDate.of(2028, 2, 29);
    assertEquals(0, Book.late(d, d.minusDays(1), 50));
    assertEquals(0, Book.late(d, d, 50));
    assertEquals(50, Book.late(d, d.plusDays(1), 50));
    assertEquals(200, Book.late(d, d.plusDays(4), 50));
  }

  @Test
  void cents() {
    assertEquals(0, Rules.money("0"));
    assertEquals(1, Rules.money("0.01"));
    assertThrows(Problem.class, () -> Rules.money("0.001"));
    assertThrows(Problem.class, () -> Rules.money("-1"));
  }

  @Test
  void input() {
    assertThrows(Problem.class, () -> Book.scan("x y"));
    assertThrows(Problem.class, () -> Rules.password("short"));
  }
}
