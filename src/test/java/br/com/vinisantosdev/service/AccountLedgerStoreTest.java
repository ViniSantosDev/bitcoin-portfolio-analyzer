package br.com.vinisantosdev.service;
import br.com.vinisantosdev.model.AccountLedger;
import br.com.vinisantosdev.resource.ApiException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class AccountLedgerStoreTest {
    private final Clock clock=Clock.fixed(Instant.parse("2026-12-14T12:00:00Z"),ZoneOffset.UTC);
    private final ObjectMapper mapper=new ObjectMapper().registerModule(new JavaTimeModule());
    private AccountLedger sample(){UUID w=UUID.randomUUID();return new AccountLedger(1,List.of(new AccountLedger.Wallet(w,"Synthetic")),List.of(new AccountLedger.Entry(UUID.randomUUID(),"BUY",LocalDate.of(2026,9,12),w,null,100000L,10000L,"")));}
    private JdbcTemplate jdbc(){return new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1","sa",""));}
    @Test void ownersCannotReadOrOverwriteEachOther(){var store=new AccountLedgerStore(jdbc(),mapper,clock);String a=AccountLedgerStore.ownerKey("A"),b=AccountLedgerStore.ownerKey("B");var data=sample();store.save(a,0,data);assertEquals(data,store.load(a).data());assertEquals(0,store.load(b).revision());assertNotEquals(a,b);}
    @Test void staleRevisionCannotOverwriteAndASecondStoreRetainsTheData(){var jdbc=jdbc();var store=new AccountLedgerStore(jdbc,mapper,clock);var first=store.save("owner",0,sample());assertEquals(1,first.revision());assertEquals(409,assertThrows(ApiException.class,()->store.save("owner",0,sample())).getStatus());var reopened=new AccountLedgerStore(jdbc,mapper,clock);assertEquals(first,reopened.load("owner"));assertEquals(2,reopened.save("owner",1,AccountLedger.empty()).revision());}
    @Test void invalidAmountsAndHistoricalOverdraftsAreRejected(){var s=sample();var e=s.entries().get(0);var invalid=new AccountLedger(1,s.wallets(),List.of(new AccountLedger.Entry(e.id(),"SELL",e.date(),e.walletId(),null,e.sats(),100L,"")));assertThrows(ApiException.class,()->invalid.validate(clock));assertThrows(ApiException.class,()->new AccountLedger(1,s.wallets(),List.of(e,e)).validate(clock));}
    @Test void futureDatesAndTransferToSelfAreRejected(){var s=sample();var e=s.entries().get(0);assertThrows(ApiException.class,()->new AccountLedger(1,s.wallets(),List.of(new AccountLedger.Entry(e.id(),"BUY",LocalDate.of(2099,1,1),e.walletId(),null,e.sats(),e.cents(),""))).validate(clock));assertThrows(ApiException.class,()->new AccountLedger(1,s.wallets(),List.of(e,new AccountLedger.Entry(UUID.randomUUID(),"TRANSFER",e.date(),e.walletId(),e.walletId(),1,null,""))).validate(clock));}
}
