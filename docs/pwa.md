# Primeira interface Bitfolio

Refs #13 e #14. Esta entrega antecipa a interface de planejamento sem substituir
o domínio de portfólios que ainda depende de #5–#12.

Atualização: o dashboard de patrimônio, cadastro manual e conta Google estão
descritos em [dashboard.md](dashboard.md) e [google-login.md](google-login.md).
Os três conjuntos são explícitos: patrimônio no navegador/conta, planejamento
de baldes local e importação CSV legada no backend. Não há migração silenciosa.

## Dois armazenamentos explícitos

| Dados | Onde ficam | Duração e transporte |
|---|---|---|
| Colchão, usos, plano, ATH e cotação manual | localStorage `bitfolio-planner-v1` | Persistem no navegador; JSON exportável/restaurável |
| Demonstração | Memória da aba, separada do plano real | Perdida ao sair ou recarregar |
| Extratos importados | `PortfolioStore` local do Spring Boot | Perdidos ao reiniciar o servidor; fora do JSON de planejamento |
| Cotação automática | Memória da aba | Expira em dois minutos; não é exportada nem usada como custo histórico |

O JSON não é criptografado. A interface não recebe seed, chave privada ou xpub.
Uso compartilhado do navegador dá acesso ao plano local. Nenhum extrato é
enviado ao Sites ou à Coinbase pelo app; apenas as consultas spot saem para a API.
Limpar dados do site ou usar outro perfil/dispositivo não preserva o plano sem backup.

## Regras

Reserva = adições − retiradas − usos. Registrar uso não cadastra BTC comprado.
Gatilho = preço USD atual / ATH USD manual; o gatilho não representa uma ordem
nem garante financiamento dos baldes. O saldo disponível é compartilhado entre eles.
Usos parciais e fora de ordem são permitidos. Antes de um gatilho não atingido,
o formulário pede reconhecimento. O app bloqueia saldo negativo, exceder o valor
de um balde, apagar uma adição que deixaria saldo negativo ou remover um nível
com uso registrado. Alterar ATH recalcula elegibilidade, não o histórico.

Todos os valores do planejamento são inteiros em centavos, com teto de R$ 1 bilhão
por valor e para o saldo final. Backups são validados e campos desconhecidos
descartados. Observações são renderizadas como texto escapado. Mudanças em outra
aba atualizam o estado e fecham um formulário aberto para evitar edição desatualizada.

## PWA e hospedagem

`index.html` é servido pelo Spring no contexto existente ou copiado com os assets
por `scripts/build-web.mjs` para `dist/`. Caminhos e escopo são relativos para
funcionar também em subdiretório. O manifesto declara standalone e ícones PNG
192/512 px e apple-touch-icon 180 px. HTTPS é necessário fora de localhost.

O worker usa uma lista fechada de assets públicos e nunca intercepta `/api`,
fontes de cotação ou arquivos de usuário. Atualizações usam rede primeiro;
sem rede, há fallback apenas para o shell. Dados financeiros não são embutidos
no HTML nem nos testes. Atualizações futuras devem incrementar a versão do cache
ao mudar o conjunto de arquivos do shell.

No domínio público a importação privada permanece indisponível. O backend
continua vinculado a loopback, com validação de Host/Origin e cabeçalho nas
mutações. Uma futura API hospedada exige autenticação/autorização própria.

## Próximas integrações

Cadastro manual, carteiras, histórico de custo/FX, conciliação, gráficos de
aportes econômicos e planos de venda estão nas issues existentes. O painel
desta edição mostra a **reserva**, não um patrimônio BTC calculado com dados incompletos.
