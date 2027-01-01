package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class DatesAndTimesTest implements RewriteTest {

    @DocumentExample
    @Test
    void monthsAndDaysOfWeekUseEnums() {
        rewriteRun(
          spec -> spec.recipe(new MonthsAndDaysOfWeekShouldUseEnums()),
          java(
            """
              import java.time.DayOfWeek;
              import java.time.LocalDate;
              import java.time.LocalDateTime;
              import java.time.Month;
              import java.time.MonthDay;
              import java.time.YearMonth;
              import java.time.ZoneId;
              import java.time.ZoneOffset;

              class Calendar {
                  void dates(Month month) {
                      LocalDate date = LocalDate.of(2024, 1, 15);
                      YearMonth yearMonth = YearMonth.of(2024, 6);
                      MonthDay christmas = MonthDay.of(12, 25);
                      LocalDateTime minute = LocalDateTime.of(2024, 2, 1, 10, 30);
                      LocalDateTime second = LocalDateTime.of(2024, 3, 1, 10, 30, 15);
                      LocalDateTime nano = LocalDateTime.of(2024, 4, 1, 10, 30, 15, 1);
                      Month may = Month.of(5);
                      DayOfWeek monday = DayOfWeek.of(1);

                      LocalDate today = LocalDate.now(ZoneOffset.UTC);
                      if (today.getMonthValue() == 9) {
                          System.out.println("September");
                      }
                      DayOfWeek day = LocalDate.now(ZoneId.of("Europe/Paris")).getDayOfWeek();
                      boolean isWeekend = day.getValue() == 6 || 7 == day.getValue();
                      boolean notJuly = month.getValue() != 7;
                  }
              }
              """,
            """
              import java.time.DayOfWeek;
              import java.time.LocalDate;
              import java.time.LocalDateTime;
              import java.time.Month;
              import java.time.MonthDay;
              import java.time.YearMonth;
              import java.time.ZoneId;
              import java.time.ZoneOffset;

              class Calendar {
                  void dates(Month month) {
                      LocalDate date = LocalDate.of(2024, Month.JANUARY, 15);
                      YearMonth yearMonth = YearMonth.of(2024, Month.JUNE);
                      MonthDay christmas = MonthDay.of(Month.DECEMBER, 25);
                      LocalDateTime minute = LocalDateTime.of(2024, Month.FEBRUARY, 1, 10, 30);
                      LocalDateTime second = LocalDateTime.of(2024, Month.MARCH, 1, 10, 30, 15);
                      LocalDateTime nano = LocalDateTime.of(2024, Month.APRIL, 1, 10, 30, 15, 1);
                      Month may = Month.MAY;
                      DayOfWeek monday = DayOfWeek.MONDAY;

                      LocalDate today = LocalDate.now(ZoneOffset.UTC);
                      if (today.getMonth() == Month.SEPTEMBER) {
                          System.out.println("September");
                      }
                      DayOfWeek day = LocalDate.now(ZoneId.of("Europe/Paris")).getDayOfWeek();
                      boolean isWeekend = day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
                      boolean notJuly = month != Month.JULY;
                  }
              }
              """
          )
        );
    }

    @Test
    void importsTheEnumsItNames() {
        rewriteRun(
          spec -> spec.recipe(new MonthsAndDaysOfWeekShouldUseEnums()),
          java(
            """
              import java.time.LocalDate;
              import java.time.YearMonth;

              class Calendar {
                  boolean dates(LocalDate date, YearMonth month) {
                      LocalDate first = LocalDate.of(2024, 10, 1);
                      return date.getDayOfWeek().getValue() == 5 && month.getMonthValue() == 11;
                  }
              }
              """,
            """
              import java.time.DayOfWeek;
              import java.time.LocalDate;
              import java.time.Month;
              import java.time.YearMonth;

              class Calendar {
                  boolean dates(LocalDate date, YearMonth month) {
                      LocalDate first = LocalDate.of(2024, Month.OCTOBER, 1);
                      return date.getDayOfWeek() == DayOfWeek.FRIDAY && month.getMonth() == Month.NOVEMBER;
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesNumbersThatAreNotMonthsOrDays() {
        rewriteRun(
          spec -> spec.recipe(new MonthsAndDaysOfWeekShouldUseEnums()),
          java(
            """
              import java.time.DayOfWeek;
              import java.time.LocalDate;
              import java.time.Month;
              import java.time.ZoneOffset;
              import java.time.ZonedDateTime;

              class Calendar {
                  void dates(int m, LocalDate date, DayOfWeek day) {
                      LocalDate variable = LocalDate.of(2024, m, 15);
                      LocalDate day15 = LocalDate.of(2024, 13, 15);
                      LocalDate ofYearDay = LocalDate.ofYearDay(2024, 3);
                      ZonedDateTime zoned = ZonedDateTime.of(2024, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
                      Month invalid = Month.of(0);
                      DayOfWeek eighth = DayOfWeek.of(8);
                      boolean a = date.getMonthValue() == 13;
                      boolean b = date.getMonthValue() > 6;
                      boolean c = day.getValue() == 0;
                      boolean d = date.getDayOfMonth() == 1;
                      boolean e = date.getMonthValue() == m;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void currentTimesAreCreatedDirectly() {
        rewriteRun(
          spec -> spec.recipe(new CurrentTimesShouldBeCreatedDirectly()),
          java(
            """
              import java.time.Clock;
              import java.time.Instant;
              import java.time.LocalDate;
              import java.time.LocalDateTime;
              import java.time.LocalTime;
              import java.time.OffsetDateTime;
              import java.time.Year;
              import java.time.YearMonth;
              import java.time.ZoneId;
              import java.time.ZoneOffset;
              import java.time.ZonedDateTime;

              class Clocks {
                  void execute(ZoneId zoneId, Clock clock) {
                      LocalDate date = LocalDate.from(Instant.now().atZone(ZoneId.of("UTC")));
                      LocalTime time = LocalTime.from(LocalTime.now(zoneId));
                      YearMonth yearMonth = YearMonth.from(ZonedDateTime.now(clock));
                      Year year = Year.from(LocalDate.now());
                      LocalDateTime local = LocalDateTime.from(OffsetDateTime.now(zoneId));
                      Instant instant = Instant.from(ZonedDateTime.now(clock));
                      OffsetDateTime offset = OffsetDateTime.from(ZonedDateTime.now());
                      LocalDate atOffset = LocalDate.from(Instant.now().atOffset(ZoneOffset.UTC));
                      ZonedDateTime zoned = ZonedDateTime.from(Instant.now().atZone(zoneId));
                  }
              }
              """,
            """
              import java.time.Clock;
              import java.time.Instant;
              import java.time.LocalDate;
              import java.time.LocalDateTime;
              import java.time.LocalTime;
              import java.time.OffsetDateTime;
              import java.time.Year;
              import java.time.YearMonth;
              import java.time.ZoneId;
              import java.time.ZoneOffset;
              import java.time.ZonedDateTime;

              class Clocks {
                  void execute(ZoneId zoneId, Clock clock) {
                      LocalDate date = LocalDate.now(ZoneId.of("UTC"));
                      LocalTime time = LocalTime.now(zoneId);
                      YearMonth yearMonth = YearMonth.now(clock);
                      Year year = Year.now();
                      LocalDateTime local = LocalDateTime.now(zoneId);
                      Instant instant = Instant.now(clock);
                      OffsetDateTime offset = OffsetDateTime.now();
                      LocalDate atOffset = LocalDate.now(ZoneOffset.UTC);
                      ZonedDateTime zoned = ZonedDateTime.now(zoneId);
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesConversionsThatAreNotTheSameAsNow() {
        rewriteRun(
          spec -> spec.recipe(new CurrentTimesShouldBeCreatedDirectly()),
          java(
            """
              import java.time.Clock;
              import java.time.Instant;
              import java.time.LocalDate;
              import java.time.LocalDateTime;
              import java.time.LocalTime;
              import java.time.OffsetDateTime;
              import java.time.ZoneId;
              import java.time.ZonedDateTime;
              import java.time.temporal.TemporalAccessor;

              class Clocks {
                  void execute(ZoneId zoneId, Clock clock, TemporalAccessor accessor, ZonedDateTime when) {
                      Instant fromZone = Instant.from(ZonedDateTime.now(zoneId));
                      Instant fromLocal = Instant.from(LocalDateTime.now());
                      LocalDate fromTime = LocalDate.from(LocalTime.now());
                      ZonedDateTime fromOffset = ZonedDateTime.from(OffsetDateTime.now());
                      LocalDate fromAccessor = LocalDate.from(accessor);
                      LocalDate fromValue = LocalDate.from(when);
                      LocalDate clockZone = LocalDate.from(Instant.now(clock).atZone(zoneId));
                      Instant instantAtZone = Instant.from(Instant.now().atZone(zoneId));
                      LocalDate parsed = LocalDate.parse("2024-01-01");
                  }
              }
              """
          )
        );
    }
}
