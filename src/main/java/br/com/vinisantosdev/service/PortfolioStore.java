package br.com.vinisantosdev.service;

import br.com.vinisantosdev.model.Importacao.*;
import br.com.vinisantosdev.resource.ApiException;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.time.Duration;
import java.util.*;

/** Armazenamento local efêmero. Operações de confirmação são atômicas e não fazem I/O. */
@Service
public class PortfolioStore {
    private final Map<UUID, State> portfolios = new LinkedHashMap<>();
    private final Clock clock;
    public PortfolioStore(Clock clock) { this.clock = clock; }

    public synchronized Portfolio criar(String nome) {
        if (nome == null || nome.isBlank() || nome.length() > 80 || nome.chars().anyMatch(Character::isISOControl)) {
            throw new ApiException(400, "NOME_INVALIDO", "Informe um nome de até 80 caracteres.");
        }
        if (portfolios.size() >= 10) throw new ApiException(409, "LIMITE_PORTFOLIOS", "Limite de portfólios locais atingido.");
        UUID id = UUID.randomUUID();
        portfolios.put(id, new State(nome.strip()));
        return consultar(id);
    }

    public synchronized Portfolio consultar(UUID id) {
        State s = state(id);
        return new Portfolio(id, s.nome, s.versao, s.transacoes, s.avisos);
    }

    public synchronized void excluir(UUID id) { state(id); portfolios.remove(id); }

    public synchronized Preview preparar(UUID id, long versao, List<Lancamento> txs,
            Set<String> hashes, List<String> avisos) {
        State s = state(id);
        if (s.versao != versao) throw desatualizada();
        if (txs.isEmpty() || txs.size() > 1000) throw new ApiException(413, "LIMITE_LANCAMENTOS", "O lote deve conter entre 1 e 1.000 lançamentos.");
        s.previews.values().removeIf(p -> !clock.instant().isBefore(p.preview.expiraEm()));
        if (s.previews.size() >= 3) throw new ApiException(409, "LIMITE_PREVIAS", "Aguarde a expiração das prévias pendentes.");
        Preview preview = new Preview(UUID.randomUUID(), id, versao, clock.instant().plus(Duration.ofMinutes(10)), txs, avisos);
        s.previews.put(preview.id(), new Pending(preview, Set.copyOf(hashes)));
        return preview;
    }

    public synchronized Confirmacao confirmar(UUID id, UUID previewId) {
        State s = state(id);
        Pending pending = s.previews.get(previewId);
        if (pending == null) throw new ApiException(404, "PREVIA_NAO_ENCONTRADA", "Prévia não encontrada neste portfólio.");
        if (!clock.instant().isBefore(pending.preview.expiraEm())) {
            throw new ApiException(410, "PREVIA_EXPIRADA", "A prévia expirou. Envie os arquivos novamente.");
        }
        if (pending.confirmacao != null) return pending.confirmacao;
        if (s.versao != pending.preview.versao()) throw desatualizada();
        if (!Collections.disjoint(s.hashes, pending.hashes)) {
            throw new ApiException(409, "ARQUIVO_JA_IMPORTADO", "Um arquivo deste lote já foi importado neste portfólio.");
        }
        if (s.transacoes.size() + pending.preview.transacoes().size() > 5000) {
            throw new ApiException(413, "LIMITE_PORTFOLIO", "Limite de lançamentos do portfólio atingido.");
        }
        var next = new ArrayList<>(s.transacoes);
        next.addAll(pending.preview.transacoes());
        s.transacoes = List.copyOf(next);
        s.hashes.addAll(pending.hashes);
        var warnings = new LinkedHashSet<>(s.avisos);
        warnings.addAll(pending.preview.avisos());
        s.avisos = List.copyOf(warnings);
        s.versao++;
        pending.confirmacao = new Confirmacao(previewId, id, pending.preview.transacoes().size(), next.size(), s.versao);
        return pending.confirmacao;
    }

    private State state(UUID id) {
        State s = portfolios.get(id);
        if (s == null) throw new ApiException(404, "PORTFOLIO_NAO_ENCONTRADO", "Portfólio não encontrado.");
        return s;
    }
    private ApiException desatualizada() {
        return new ApiException(409, "PREVIA_DESATUALIZADA", "O portfólio mudou. Gere uma nova prévia antes de confirmar.");
    }
    private static class State {
        final String nome;
        long versao;
        List<Lancamento> transacoes = List.of();
        List<String> avisos = List.of();
        final Set<String> hashes = new HashSet<>();
        final Map<UUID, Pending> previews = new HashMap<>();
        State(String nome) { this.nome = nome; }
    }
    private static class Pending {
        final Preview preview;
        final Set<String> hashes;
        Confirmacao confirmacao;
        Pending(Preview preview, Set<String> hashes) { this.preview = preview; this.hashes = hashes; }
    }
}
