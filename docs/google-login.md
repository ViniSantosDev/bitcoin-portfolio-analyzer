# Google, patrimônio e sincronização entre dispositivos

O perfil `google` implementa login OIDC no backend Java e um portfólio persistente
por usuário. A publicação estática do Sites continua separada: ela não executa
Java, não configura o cliente Google e não passa a sincronizar por ter um botão.
O acesso privado do Sites via ChatGPT também não equivale ao login Google do Bitfolio.

## Configuração necessária para ativar

1. No Google Cloud, crie um cliente OAuth do tipo **Aplicativo da Web** e configure
   a tela de consentimento. Os escopos usados são apenas `openid`, `profile` e `email`.
2. Defina a URL HTTPS pública do backend. O frontend e a API devem estar na mesma
   origem. Com o contexto padrão, por exemplo:
   `https://bitfolio.seu-dominio.example/bitcoin-portfolio-analyzer`.
3. Cadastre no cliente Google o redirect URI exato:
   `https://bitfolio.seu-dominio.example/bitcoin-portfolio-analyzer/login/oauth2/code/google`.
4. Configure no ambiente do servidor as variáveis listadas em `.env.example`.
   Client Secret e senha do banco nunca entram no Git, no browser ou no chat.
5. Use PostgreSQL persistente com TLS ou H2 em um volume privado persistente.
   O perfil rejeita banco em memória. Arquivo H2 em disco efêmero de contêiner
   também será perdido quando a instância for recriada: monte um volume durável.
6. Execute o JAR com o perfil `google` e exponha-o por HTTPS. Preserve o caminho
   do contexto no proxy. O redirect URI é fixado pela configuração e não deriva
   de cabeçalhos encaminhados enviados pelo cliente.

Nenhum serviço de hospedagem/banco foi contratado ou provisionado por este PR.
APIs públicas sem chave não significam hospedagem e armazenamento gratuitos
sem limites. Escolha o plano e a política de backup do servidor antes do uso real.

## Segurança e persistência

- Spring Security executa OAuth/OIDC, validação do ID token, state/nonce e sessão.
  Tokens de autenticação não são guardados no localStorage.
- Cookie de sessão HttpOnly, Secure, SameSite=Lax; tempo ocioso de 30 minutos.
- CSRF em gravações e logout. O frontend obtém o token por `/api/account` e o
  mantém apenas em memória. Não há CORS aberto nem API remota configurável pelo usuário.
- O proprietário vem do `sub` OIDC validado. Nome/e-mail e IDs enviados pelo
  cliente não escolhem o proprietário. Todas as consultas SQL vinculam o owner.
- `PUT /api/ledger` usa revisão otimista: versões antigas recebem 409 sem
  sobrescrever uma atualização feita por outro dispositivo.
- Endpoints de portfólios legados sem proprietário são bloqueados no perfil Google.
  O modo `local` continua sendo o padrão e mantém o filtro de loopback/Host/Origin.
- Dados financeiros ficam no banco do app; não são enviados ao Google como
  escopo de Drive nem são publicados na prévia. O navegador guarda uma cópia
  separada por conta. Ela não é criptografada e exige um dispositivo confiável.

Em novo dispositivo, entre na mesma conta e o backend recupera o portfólio.
Dados locais existentes **não são importados automaticamente** para a conta:
exporte o patrimônio JSON no modo local e restaure-o após entrar, conferindo
antes a confirmação de substituição. O colchão de baldes permanece local nesta etapa.

## Endpoints

| Rota | Contrato |
|---|---|
| `GET /api/account` | Estado de autenticação e CSRF; nunca retorna tokens Google |
| `GET /api/ledger` | Snapshot somente do usuário autenticado |
| `PUT /api/ledger` | `{revision,data}`; valida o portfólio e grava com CAS |
| `GET /api/benchmarks?from=YYYY-MM-DD` | Fontes públicas; no perfil Google exige login |
| `GET /oauth2/authorization/google` | Início do login por navegação normal |
| `POST /logout` | Logout com CSRF |

O cadastro em Google Cloud e o ciclo real de login não são simulados como
concluídos por testes: faltam as credenciais e o ambiente HTTPS definitivo.
