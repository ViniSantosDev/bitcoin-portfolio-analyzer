# Bitfolio · Bitcoin Portfolio Analyzer

Aplicação web responsiva com planejamento de liquidez e baldes de Bitcoin,
mais backend Java 17/Spring Boot para importação de extratos com prévia.

## Dashboard de patrimônio e conta Google

O **Painel** agora mostra posição BTC atual, compras registradas, custo médio
remanescente, resultado realizado e não realizado, aportes por mês/carteira e
comparação dos mesmos fluxos com CDI, dólar e S&P 500 em reais. Aportes usam
datas/valores do comprovante; transferências próprias não são compras.

**Aportes** permite criar/editar/excluir compras, vendas, transferências próprias
e entradas sem custo conhecido. **Carteiras** organiza a posição por objetivo.
Há filtros de seis/doze meses e histórico completo, demonstração sintética e
backup JSON específico de patrimônio, separado do backup do colchão.

- No modo local e na edição estática, o patrimônio fica no navegador.
- No perfil backend `google`, o login OIDC e o banco persistente permitem abrir
  o mesmo portfólio em outro dispositivo. Nenhum dado local é enviado à conta
  automaticamente: restaure o backup após entrar, conferindo a substituição.
- O perfil Google precisa de Client ID/Secret e URL HTTPS próprios. O Sites
  estático não executa esse backend; sua autenticação ChatGPT é independente.
- O modo Google mantém CSRF e sessões seguras e bloqueia as rotas legadas de
  portfólio sem proprietário. O modo local continua restrito a loopback.

Configuração: [Google e persistência](docs/google-login.md).
Cálculos, fontes e limites: [Dashboard e comparações](docs/dashboard.md).
O CDI vem da série diária SGS 12; S&P 500 é índice de preços sem dividendos,
via FRED, convertido pelo câmbio SGS 1. Falhas de APIs são explícitas, não
substituídas por valores fictícios. S&P 500 requer o backend; fontes diretas na
edição estática também dependem do CORS/disponibilidade dos provedores.

## Interface web e iPhone

Abra `http://localhost:8080/bitcoin-portfolio-analyzer/` após iniciar o Spring Boot.
A interface inclui dashboard de patrimônio, aportes, carteiras, colchão e
baldes, ajustes, backups JSON e importação CSV local separada.

- Colchão com adições, retiradas e usos parciais ou fora de ordem.
- Plano padrão de R$ 4.000 por balde, de −20% a −80%, configurável.
- ATH informado pelo usuário em USD com data; não é uma máxima verificada por API.
- Cotação spot BRL/USD via API pública Coinbase, sem chave. Atualização com o app
  aberto, validade de dois minutos, identificação de origem e ajuste manual.
  Falhas não recebem preço fictício. O horário exibido é o da consulta, pois o
  spot não fornece o horário efetivo do preço. Cotação atual nunca preenche custo histórico.
- Planejamento salvo em localStorage, dinheiro calculado em centavos, datas de
  movimentação locais e `created_at`/exportação com offset de Brasília (`-03:00`).
- Exportação e restauração JSON com prévia/confirmacão, versão e validação de
  valores, datas, IDs e saldo. Limite de 5 MiB e 5.000 movimentos. O backup contém
  somente o planejamento, não os extratos em memória no backend.
- Modo de exemplo fictício separado dos dados reais. Sai do exemplo sem sobrescrevê-los.
- Manifesto PWA, ícones para iOS e service worker que guarda apenas os arquivos
  públicos da interface. APIs, cotações e backups nunca entram nesse cache.

Para hospedar **somente a interface** em um serviço estático HTTPS:

```bash
node scripts/build-web.mjs
# Publique o conteúdo de dist/ em um host estático HTTPS.
```

No Safari do iPhone: Compartilhar → Adicionar à Tela de Início. O planejamento
funciona offline após a primeira abertura e instalação do service worker.
Preço automático exige internet. Cada navegador/dispositivo mantém seus dados:
use exportar/restaurar para transportá-los. Não há sincronização, alertas push,
execução de ordens ou envio de e-mail nesta edição.

Essa hospedagem estática **não publica o backend**. Em um domínio remoto, a tela
de portfólio explica que o upload de CSV depende do servidor local. Não há campo
para configurar outro servidor privado, e o filtro de acesso local permanece intacto.
O cadastro manual de patrimônio e carteiras já está disponível. A conciliação
on-chain e a migração do importador legado seguem no roadmap; os dados de
portfólio importados não entram automaticamente no novo cadastro.

Confira [a arquitetura e os limites da PWA](docs/pwa.md).

O projeto está evoluindo para um gerenciador de carteiras com interface web,
lançamentos manuais, backups portáteis e conciliação on-chain. O escopo e a ordem
de implementação estão no [roadmap #1](https://github.com/ViniSantosDev/bitcoin-portfolio-analyzer/issues/1).

## Executar localmente

Requer JDK 17 ou superior e acesso ao Maven Central na primeira execução.

```bash
bash ./mvnw test
bash ./mvnw spring-boot:run
```

A aplicação inicia em `127.0.0.1:8080` com contexto `/bitcoin-portfolio-analyzer`.
A interface está disponível nesse endereço. Os portfólios importados e suas
prévias ficam separados em memória e são perdidos ao reiniciar o processo;
o planejamento de liquidez é salvo separadamente no navegador.

Esta versão é para um usuário em um computador confiável. Ela não oferece
autenticação entre pessoas. IDs de portfólio não são credenciais de acesso.
O filtro restringe endereço remoto a loopback, valida Host e Origin e exige
`X-Portfolio-Request: 1` nas operações que alteram estado. Cabeçalhos encaminhados
não são usados para autorizar acesso. Respostas não são armazenadas em cache
pelo navegador. Não há CORS aberto.

`bitfolio.access.mode` aceita apenas `local`; outros valores impedem a inicialização.
Não exponha esta versão via proxy, túnel ou hospedagem compartilhada: autenticação
e autorização por proprietário precisam ser implementadas antes desse uso.
O endpoint antigo `POST /api/processar` retorna **410** e não lê mais diretórios.

## Upload com prévia e confirmação

Todas as rotas abaixo usam o prefixo `/bitcoin-portfolio-analyzer`.

| Método e rota | Resultado |
|---|---|
| `POST /api/portfolios` com JSON `{"nome":"Principal"}` | Cria um portfólio e retorna seu `id`. |
| `GET /api/portfolios/{id}` | Retorna os lançamentos e avisos desse portfólio. |
| `POST /api/portfolios/{id}/importacoes/preview` | Recebe multipart com um a três arquivos no campo `files`. Não altera saldo. |
| `POST /api/portfolios/{id}/importacoes/{previa}/confirmar` | Confirma a prévia armazenada no servidor. Não recebe valores editáveis do cliente. |
| `GET /api/portfolios/{id}/resumo` | Analisa um snapshot do portfólio usando a cotação atual disponível. |
| `DELETE /api/portfolios/{id}` | Exclui os dados em memória e prévias do portfólio. |

Exemplo de criação e upload pelo terminal. Substitua `PORTFOLIO_ID` e
`PREVIA_ID` pelos IDs retornados; os arquivos ficam no seu computador:

```bash
curl -X POST http://localhost:8080/bitcoin-portfolio-analyzer/api/portfolios \
  -H 'X-Portfolio-Request: 1' -H 'Content-Type: application/json' \
  --data '{"nome":"Principal"}'

curl http://localhost:8080/bitcoin-portfolio-analyzer/api/portfolios/PORTFOLIO_ID/importacoes/preview \
  -H 'X-Portfolio-Request: 1' -F 'files=@extrato.csv'

# Confira transações e avisos da prévia antes de confirmar.
curl -X POST http://localhost:8080/bitcoin-portfolio-analyzer/api/portfolios/PORTFOLIO_ID/importacoes/PREVIA_ID/confirmar \
  -H 'X-Portfolio-Request: 1'
```

Prévia válida por 10 minutos, vinculada ao ID e à versão do portfólio. Se o
portfólio mudar, gere uma nova prévia. Confirmar novamente o mesmo ID dentro
da validade retorna o recibo anterior sem adicionar dados. Reimportar um arquivo
de conteúdo idêntico em outro lote do mesmo portfólio gera conflito. Duplicação
de operações em arquivos diferentes ou fontes sobrepostas ainda depende de #10
e #12; o hash do arquivo não substitui conciliação por transação.

Limites: 1 MiB por arquivo, 4 MiB por requisição multipart, três arquivos por
lote, 2.000 linhas por CSV, 1.000 lançamentos por prévia, três prévias por
portfólio, 5.000 lançamentos por portfólio e dez portfólios por processo.
O leitor também limita bytes efetivamente lidos, não apenas o tamanho declarado.
Prévias expiradas são liberadas ao preparar novos lotes. Não são mantidos os
arquivos brutos, nem usados os nomes enviados como caminhos de disco.

O formato aceito nesta etapa é CSV UTF-8, opcionalmente com BOM, delimitado por
vírgula ou ponto e vírgula. Cabeçalho: `data,categoria,moeda,quantidade,saldo`
(também aceita `timestamp/category/currency/amount/balance` nas mesmas posições).
Datas ISO locais, como `2025-01-01 12:00:00`; quantidades sem separador de milhar.
Categorias: negociação/trade/compra/venda. Cada horário deve ter exatamente uma
linha BTC e uma BRL com sinais opostos. Operações ambíguas, incompletas, de
depósito/taxa ou fora desse formato são rejeitadas sem importação parcial.
Aspas na mesma linha são suportadas; campos com quebras de linha não são.
XLSX, PDFs e compactados não são aceitos nesta etapa, mesmo renomeados para CSV.

Falhas retornam JSON com `codigo` e `mensagem`, sem stack trace, corpo do extrato
ou caminhos locais. Nome inválido, erro de CSV, limite de upload, prévia expirada
e conflito usam status HTTP explícitos. O parser não imprime dados financeiros.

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

- O adaptador legado ainda estima taxas adicionais em **0,5%**. A prévia e o
  portfólio retornam um aviso explícito; não confunda essa estimativa com taxas
  do comprovante. A importação de taxas reais, formatos mais amplos e IDs de
  ordem estão em [#10](https://github.com/ViniSantosDev/bitcoin-portfolio-analyzer/issues/10).
  Ordens que não podem ser separadas pelo formato atual são rejeitadas.
- A avaliação de mercado usa o ticker BTC/BRL do Mercado Bitcoin. Ela não fornece
  o preço histórico pago em uma compra; histórico e câmbio são entregas de
  [#9](https://github.com/ViniSantosDev/bitcoin-portfolio-analyzer/issues/9).
- O cadastro novo já suporta carteiras e transferências próprias. Custos em USD,
  leitura de chaves públicas e migração/conciliação com importações legadas
  continuam em etapas posteriores do roadmap.

## Validação

```bash
node --test frontend-tests/*.test.mjs
# QA automatizado opcional, em ambiente de desenvolvimento autorizado:
npm ci --ignore-scripts
npx playwright install chromium
npm run test:browser
```

Os testes de navegador usam somente dados sintéticos em um servidor isolado.
Cobrem layouts de 390/1440 px, reserva, usos parciais, persistência, backup,
isolamento da demonstração, escape de observações e cache offline em subdiretório.
O CI executa os testes de modelo e do backend. O teste de navegador é opcional.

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

O resultado de `/api/portfolios/{id}/resumo` inclui a mesma cotação usada na análise. Sem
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
