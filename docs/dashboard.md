# Dashboard de patrimônio BTC

## Valores e eventos

O painel mostra patrimônio BTC na cotação atual, posição por carteira, compras
registradas (custo total pago), preço médio do saldo remanescente e resultados
realizado/não realizado. `BUY` inclui o custo efetivamente pago com taxas;
`SELL` inclui a receita líquida efetiva. A quantidade é a do comprovante, em
satoshis inteiros. A cotação atual nunca estima uma quantidade ou custo antigo.

Venda parcial baixa o custo médio da carteira proporcionalmente. Transferência
própria mantém quantidade/custo entre carteiras e não cria aporte ou lucro.
Nesta etapa transferências não modelam uma taxa BTC adicional: concilie esse
tipo de saída antes de cadastrar a transferência líquida. `RECEIVE` representa
entrada sem custo conhecido e impede preço médio/lucro comparável fictício.

O gráfico mensal contém apenas compras, por data econômica e carteira, com meses
efetivamente vazios aparecendo como zero. Filtros de seis/doze meses e histórico
completo não mudam os lançamentos. Recebimentos sem custo e transferências não
aparecem como compras. Reserva dos baldes não integra o patrimônio BTC.

Backup **Patrimônio** contém carteiras e lançamentos; o backup de **Planejamento**
existente contém colchão e baldes. A restauração é explícita e substitui um desses
conjuntos, sem alterar o outro. O importador legado de CSV continua separado e
não migra automaticamente para o novo cadastro.

## Referências de comparação

| Série | Fonte | Uso |
|---|---|---|
| CDI diário | Banco Central SGS 12 | 100% CDI bruto, percentual ao dia |
| USD/BRL | Banco Central SGS 1 | Câmbio histórico para entradas e valor terminal |
| BTC/USD diário | Leta `/btc/data/market.json` | Avaliação histórica, nunca custo de compra |
| S&P 500 | FRED / S&P Dow Jones Indices | Índice de preços, sem dividendos; até dez anos |

Cada compra é um aporte e cada venda é uma retirada para as referências. Aportes
do dia entram após a remuneração/fechamento desse dia; CDI passa a render nos
dias seguintes. Para S&P/dólar, usa-se o último fechamento disponível até a data
do fluxo. Não há uso de cotação futura para preencher fins de semana/feriados.
Retirada que exceda o saldo da referência torna essa referência indisponível,
em vez de permitir patrimônio fictício negativo.

O histórico termina na menor data final das séries disponíveis. Aportes após
essa data ainda aparecem no saldo atual e no gráfico mensal, mas só entram na
comparação quando os índices forem atualizados. Lacunas relevantes, ausência
de cobertura desde o primeiro aporte ou atraso acima de dez dias suspendem a
comparação. Custo desconhecido impede comparação dos mesmos aportes.

Não inclui IR, spread, corretagem ou dividendos. O S&P 500 em reais incorpora
câmbio e não representa a rentabilidade líquida de um ETF específico. FRED
disponibiliza consulta pública sem chave para o gráfico; a série tem termos e
restrições de reprodução que devem ser revistos antes de distribuição comercial.

O backend consulta URLs fixas, com timeout de oito segundos, limite de resposta,
cache de trinta minutos e retry de um minuto após falha. Não aceita uma URL
arbitrária do usuário. Falhas retornam pontos vazios com motivo, nunca preço zero.
A edição estática tenta CDI/FX/Leta diretamente; CORS ou indisponibilidade podem
impedir o acesso. S&P 500 só é conectado pelo backend, sem prometer dados nessa
edição. Demonstrações têm séries fictícias e nunca sobrescrevem dados reais.

## Fontes de metodologia

- Google OIDC: https://developers.google.com/identity/protocols/oauth2/openid-connect
- Spring Security: https://docs.spring.io/spring-security/reference/6.5/servlet/oauth2/login/core.html
- S&P 500 / FRED: https://fred.stlouisfed.org/series/SP500
- SGS / Banco Central: https://www3.bcb.gov.br/sgspub/
