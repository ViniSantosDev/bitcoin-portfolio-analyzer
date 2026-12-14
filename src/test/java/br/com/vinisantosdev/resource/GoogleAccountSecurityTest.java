package br.com.vinisantosdev.resource;
import br.com.vinisantosdev.service.AccountLedgerStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.profiles.active=google","BITFOLIO_PUBLIC_URL=https://example.test/bitcoin-portfolio-analyzer","GOOGLE_CLIENT_ID=test.apps.googleusercontent.com","GOOGLE_CLIENT_SECRET=synthetic-test-secret","BITFOLIO_DATABASE_URL=jdbc:h2:file:./target/google-test-ledger;DB_CLOSE_ON_EXIT=FALSE","BITFOLIO_DATABASE_PASSWORD=synthetic-db-test-password"})
@AutoConfigureMockMvc
class GoogleAccountSecurityTest {
    @Autowired MockMvc mvc;
    @Test void anonymousCannotReadOrWriteLedger() throws Exception {mvc.perform(get("/api/ledger")).andExpect(status().isUnauthorized());mvc.perform(put("/api/ledger").with(csrf()).contentType("application/json").content("{\"revision\":0,\"data\":{\"schema\":1,\"wallets\":[],\"entries\":[]}}" )).andExpect(status().isUnauthorized());}
    @Test void missingCsrfCannotWriteEvenWhenAuthenticated() throws Exception {mvc.perform(put("/api/ledger").with(oidcLogin()).contentType("application/json").content("{}")).andExpect(status().isForbidden());}
    @Test void noOwnershipIdIsAcceptedFromClientAndEachSubjectHasIndependentData() throws Exception {
        String a="A-"+java.util.UUID.randomUUID(),b="B-"+java.util.UUID.randomUUID();
        String body="{\"revision\":0,\"data\":{\"schema\":1,\"wallets\":[],\"entries\":[]}}";
        mvc.perform(put("/api/ledger").with(oidcLogin().idToken(t->t.subject(a))).with(csrf()).contentType("application/json").content(body)).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(1));
        mvc.perform(get("/api/ledger").with(oidcLogin().idToken(t->t.subject(b)))).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(0));
        mvc.perform(get("/api/account").with(oidcLogin().idToken(t->t.subject(a)))).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(AccountLedgerStore.ownerKey(a))).andExpect(jsonPath("$.csrfToken").exists());
    }
    @Test void legacyUnownedPortfolioRoutesRemainBlockedInGoogleMode() throws Exception {mvc.perform(get("/api/portfolios/11111111-1111-4111-8111-111111111111").with(oidcLogin())).andExpect(status().isForbidden());}
}
