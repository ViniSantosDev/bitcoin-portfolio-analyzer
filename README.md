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
- O serviço de mercado ainda usa um preço fixo quando o provedor falha;
  [#3](https://github.com/ViniSantosDev/bitcoin-portfolio-analyzer/issues/3) remove esse fallback.
- Cadastro de carteiras, custos em USD, transferências próprias e leitura de
  chaves públicas são entregas futuras, descritas no roadmap.

## Validação

`AnalisadorPortfolioTest` usa somente dados sintéticos e não consulta APIs.
O workflow de GitHub Actions executa `verify` com Java 17, incluindo o teste de
contexto Spring existente. Não inclua extratos, backups ou chaves de carteiras
reais no repositório ou nos testes.
