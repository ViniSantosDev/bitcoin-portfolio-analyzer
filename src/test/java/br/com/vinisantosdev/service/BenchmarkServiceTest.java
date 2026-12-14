package br.com.vinisantosdev.service;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;
class BenchmarkServiceTest {
    private final ObjectMapper mapper=new ObjectMapper();
    private final LocalDate from=LocalDate.of(2026,1,1),to=LocalDate.of(2026,1,31);
    @Test void sgsDailyPercentIsNotTreatedAsAnnualAndFuturePointsAreExcluded() throws Exception {
        var rows=BenchmarkService.parse("cdi","[{\"data\":\"02/01/2026\",\"valor\":\"0,05\"},{\"data\":\"01/02/2026\",\"valor\":\"8\"}]",mapper,from,to);assertEquals(1,rows.size());assertEquals(.05,rows.get(0).value());assertEquals("2026-01-02",rows.get(0).date());
    }
    @Test void fredMissingDaysAreOmittedInsteadOfConvertedToZero() throws Exception {var rows=BenchmarkService.parse("sp500","observation_date,SP500\n2026-01-02,6000\n2026-01-03,.\n",mapper,from,to);assertEquals(1,rows.size());assertEquals(6000,rows.get(0).value());}
    @Test void invalidAndNonfinitePricesAreRejected(){assertThrows(Exception.class,()->BenchmarkService.parse("sp500","DATE,SP500\n2026-01-02,NaN",mapper,from,to));assertThrows(Exception.class,()->BenchmarkService.parse("fx","[{\"data\":\"02/01/2026\",\"valor\":\"0\"}]",mapper,from,to));}
    @Test void btcObservationsAreBoundedByRequestedDates() throws Exception {var rows=BenchmarkService.parse("btc","{\"price\":[[\"2025-12-31\",100],[\"2026-01-02\",200],[\"2099-01-01\",999999]]}",mapper,from,to);assertEquals(1,rows.size());assertEquals(200,rows.get(0).value());}
}
