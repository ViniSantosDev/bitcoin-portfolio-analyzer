package br.com.vinisantosdev.service;

import br.com.vinisantosdev.model.AccountLedger;
import br.com.vinisantosdev.resource.ApiException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.HexFormat;

@Service
public class AccountLedgerStore {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final Clock clock;
    public record Snapshot(long revision, AccountLedger data, String updatedAt) {}
    public AccountLedgerStore(JdbcTemplate jdbc, ObjectMapper mapper, Clock clock) {
        this.jdbc=jdbc; this.mapper=mapper; this.clock=clock;
        jdbc.execute("CREATE TABLE IF NOT EXISTS bitfolio_ledgers (owner_key VARCHAR(64) PRIMARY KEY, revision BIGINT NOT NULL, payload TEXT NOT NULL, updated_at VARCHAR(40) NOT NULL)");
    }
    public static String ownerKey(String subject) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(("google:"+subject).getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException("Hash indisponível."); }
    }
    public Snapshot load(String owner) {
        var rows=jdbc.query("SELECT revision,payload,updated_at FROM bitfolio_ledgers WHERE owner_key=?",(rs,n)->{
            try { return new Snapshot(rs.getLong(1),mapper.readValue(rs.getString(2),AccountLedger.class),rs.getString(3)); }
            catch(Exception e) { throw new IllegalStateException("Não foi possível ler o portfólio salvo."); }
        },owner);
        return rows.isEmpty()?new Snapshot(0,AccountLedger.empty(),null):rows.get(0);
    }
    public Snapshot save(String owner, long expected, AccountLedger data) {
        if (expected<0 || expected==Long.MAX_VALUE || data==null) throw new ApiException(400,"VERSAO_INVALIDA","Versão de portfólio inválida.");
        var clean=data.validate(clock); String json;
        try { json=mapper.writeValueAsString(clean); } catch(Exception e) { throw new IllegalStateException("Falha ao salvar."); }
        if(json.getBytes(StandardCharsets.UTF_8).length>1_048_576) throw new ApiException(413,"PATRIMONIO_MUITO_GRANDE","O portfólio deve ter até 1 MiB.");
        String now=clock.instant().toString();
        try {
            if(expected==0) jdbc.update("INSERT INTO bitfolio_ledgers(owner_key,revision,payload,updated_at) VALUES(?,1,?,?)",owner,json,now);
            else if(jdbc.update("UPDATE bitfolio_ledgers SET revision=?,payload=?,updated_at=? WHERE owner_key=? AND revision=?",expected+1,json,now,owner,expected)!=1) conflict();
        } catch(DuplicateKeyException e) { conflict(); }
        return new Snapshot(expected+1,clean,now);
    }
    private static void conflict() { throw new ApiException(409,"VERSAO_DESATUALIZADA","Outra aba ou dispositivo atualizou o portfólio. Recarregue antes de salvar; seus dados não foram sobrescritos."); }
}
