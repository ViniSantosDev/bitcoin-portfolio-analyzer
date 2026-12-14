package br.com.vinisantosdev.resource;

import br.com.vinisantosdev.model.AccountLedger;
import br.com.vinisantosdev.service.AccountLedgerStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api")
public class AccountController {
    private final AccountLedgerStore store;
    private final String mode;
    public record Save(long revision, AccountLedger data) {}
    public AccountController(AccountLedgerStore store,@Value("${bitfolio.access.mode:local}") String mode) { this.store=store;this.mode=mode; }
    @GetMapping("/account")
    public Map<String,Object> account(Authentication auth, CsrfToken csrf) {
        Map<String,Object> result=new LinkedHashMap<>();
        boolean signed=auth!=null && auth.getPrincipal() instanceof OidcUser;
        result.put("mode",mode);result.put("authenticated",signed);
        if(signed) {
            OidcUser user=(OidcUser)auth.getPrincipal();
            result.put("id",AccountLedgerStore.ownerKey(user.getSubject()));
            result.put("name",Optional.ofNullable(user.getFullName()).orElse("Sua conta"));
        }
        if(csrf!=null) { result.put("csrfHeader",csrf.getHeaderName());result.put("csrfToken",csrf.getToken()); }
        return result;
    }
    @GetMapping("/ledger")
    public AccountLedgerStore.Snapshot get(Authentication auth) { return store.load(owner(auth)); }
    @PutMapping("/ledger")
    public AccountLedgerStore.Snapshot put(Authentication auth,@RequestBody Save request) { return store.save(owner(auth),request.revision(),request.data()); }
    private String owner(Authentication auth) {
        if(!mode.equals("google") || auth==null || !(auth.getPrincipal() instanceof OidcUser user)) throw new ApiException(401,"LOGIN_NECESSARIO","Entre na sua conta Google para sincronizar o portfólio.");
        return AccountLedgerStore.ownerKey(user.getSubject());
    }
}
