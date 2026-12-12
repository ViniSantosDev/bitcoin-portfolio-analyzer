# Bitcoin Portfolio Analyzer

Backend em Java 17 e Spring Boot para importar transações do Mercado Bitcoin e
acompanhar saldo, custos e resultado em reais.

O projeto está evoluindo para um gerenciador de carteiras com interface web,
lançamentos manuais, backups portáteis e conciliação on-chain. O escopo e a ordem
de implementação estão no [roadmap #1](https://github.com/ViniSantosDev/bitcoin-portfolio-analyzer/issues/1).

## Executar localmente

Requer JDK 17 ou superior e acesso ao Maven Central na primeira execução.

```bash
bash ./mvnw test
bash ./mvnw spring-boot:run
```

A aplicação inicia na porta 8080 com contexto `/bitcoin-portfolio-analyzer`.
Ainda não há interface web nem armazenamento durável.

O endpoint legado `POST /bitcoin-portfolio-analyzer/api/processar` recebe o header
`caminhoPasta` e processa arquivos CSV de uma pasta do servidor. Ele mantém as
transações em memória e novas importações podem acumular duplicações. Use esta
versão apenas localmente e mantenha a porta restrita ao próprio computador:
ela ainda não tem autenticação, isolamento de portfólios ou upload seguro.
Esses pontos são tratados em [#4](https://github.com/ViniSantosDev/bitcoin-portfolio-analyzer/issues/4).

## Contrato financeiro atual

- `valorBRL` é o valor bruto da compra ou receita bruta da venda.
- `taxas` é uma despesa adicional em BRL; não repita aqui uma taxa já incluída
  em `valorBRL`. Taxa nula significa que nenhuma taxa adicional foi informada.
- Na compra, o custo é valor mais taxa. Na venda, o resultado considera receita
  menos a taxa da venda. Cada taxa é descontada uma única vez.
- No tipo legado `TAXA_TRANSFERENCIA`, `quantidadeBTC` reduz a posição em BTC e
  `taxas` representa apenas uma despesa adicional distinta em reais. Não informe
  a mesma taxa de rede nas duas unidades.

O resumo atual mostra o resultado total considerando vendas e posição restante.
A separação de resultado realizado/não realizado e a correção do custo
remanescente após vendas estão planejadas em [#6](https://github.com/ViniSantosDev/bitcoin-portfolio-analyzer/issues/6).
O modelo ainda não representa custo desconhecido e estimado separadamente.

## Limitações conhecidas

- O parser atual pressupõe taxas de 0,5% e pode agrupar operações pelo horário;
  a importação será corrigida em [#10](https://github.com/ViniSantosDev/bitcoin-portfolio-analyzer/issues/10).
- A avaliação de mercado usa o ticker BTC/BRL do Mercado Bitcoin. Ela não fornece
  o preço histórico pago em uma compra; histórico e câmbio são entregas de
  [#9](https://github.com/ViniSantosDev/bitcoin-portfolio-analyzer/issues/9).
- Cadastro de carteiras, custos em USD, transferências próprias e leitura de
  chaves públicas são entregas futuras, descritas no roadmap.

## Validação

`AnalisadorPortfolioTest` usa somente dados sintéticos e não consulta APIs.
O workflow de GitHub Actions executa `verify` com Java 17, incluindo o teste de
contexto Spring existente. Não inclua extratos, backups ou chaves de carteiras
reais no repositório ou nos testes.

## Cotação atual e falhas de mercado

`GET /bitcoin-portfolio-analyzer/api/cotacao/atual` retorna `preco`, `moeda`,
`fonte`, `instante` informado pelo provedor, `obtidaEm`, `consultadaEm`,
`idadeSegundos`, `estado` e `erroAtualizacao`. Os instantes estão em UTC.

| Estado | Comportamento |
|---|---|
| `ATUAL` | Cotação dentro do TTL de 60 segundos. HTTP 200. |
| `DESATUALIZADA` | Última cotação válida com até 15 minutos de idade, identificada como antiga. HTTP 200. |
| `INDISPONIVEL` | Sem cotação válida dentro do limite. `preco` é `null`, HTTP 503. |

O resultado de `/api/processar` inclui a mesma cotação usada na análise. Sem
preço válido, saldo BTC, custo e preço médio permanecem disponíveis. Os campos
`precoAtualBTC`, `valorAtual`, `lucroPrejuizo`, `percentualRentabilidade` e
`lucro` ficam `null`, com `avaliacaoDisponivel: false`. Com cache antigo ainda
utilizável, a avaliação usa aquele preço e a resposta sinaliza `DESATUALIZADA`.
Nenhuma falha é substituída por um preço fixo ou zero.

O cliente HTTP é reutilizado, com timeout de conexão de 2 segundos e de resposta
de 5 segundos. Após falhas ou resposta antiga, há intervalo de 30 segundos entre
tentativas. Um lock de atualização impede rajadas concorrentes. HTTP 429, falha
de rede, timeout e payload inválido retornam códigos de erro sanitizados, sem
repassar corpo do provedor. Data antiga do provedor não vira atual só porque a
resposta acabou de chegar.

Configuração em `application.yml`, sob `bitfolio.api`: `bitcoin-price-url`
(HTTPS), `connect-timeout`, `request-timeout`, `cache-ttl`, `max-stale` e
`retry-delay`. Todos os prazos devem ser positivos e `max-stale` deve ser pelo
menos `cache-ttl`. O cache é apenas de cotações em memória, não de portfólios,
e é reiniciado junto com o processo.

Os testes de mercado usam relógio controlado e HTTP simulado, sem consultar
provedores públicos ou depender do preço real do BTC.
