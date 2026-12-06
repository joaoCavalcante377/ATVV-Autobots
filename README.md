# ATVV - AutoBots

Continuação da ATVIV: os grupos Toyota e Volkswagen querem acompanhar as lojas em tempo real, e as informações passam a ser entregues por **cinco APIs RESTful**. Cada API é um **micro-serviço** separado (projeto Spring Boot próprio, porta própria, processo próprio), protegido por **autenticação e autorização com JWT**.

| Micro-serviço | Porta | O que entrega | Consulta |
|---|---|---|---|
| `api-clientes` | 8081 | Clientes de cada empresa (loja), com documentos, telefones, e-mails e endereço | automanager |
| `api-funcionarios` | 8082 | Funcionários (gerentes e vendedores) de cada empresa, com perfis, documentos, telefones, e-mails e endereço | automanager |
| `api-catalogo` | 8083 | Mercadorias e serviços disponíveis para venda em cada empresa, com data de cadastro, nome, descrição e valor | automanager |
| `api-vendas` | 8084 | Serviços e peças vendidos por empresa em um período, com as vendas e o resumo dos itens | automanager |
| `api-veiculos` | 8085 | Veículos atendidos por empresa, com o proprietário e os atendimentos | `api-vendas` e `api-clientes` |

O **automanager** (porta 8080) continua sendo o sistema das lojas, com o CRUD, o login e o banco de dados da ATVIV. Os micro-serviços não acessam o banco: buscam os dados no automanager por HTTP. A `api-veiculos` não fala com o automanager: monta a resposta com os dados de outros dois micro-serviços, como pede o enunciado ("elas poderão se comunicar e trocar dados entre si para compor suas respostas").

O projeto usa Java 17, Spring Boot 3.5, Spring Security 6, Spring Web (`RestClient`) e jjwt 0.12. A comunicação entre os serviços segue o exemplo do professor ([atvv-autobots-microservico-spring](https://github.com/gerson-pn/atvv-autobots-microservico-spring)): um serviço chama o outro por HTTP. As mudanças em relação a esse exemplo estão em [Decisões](#decisões).

## Arquitetura

```
                 POST /login (token JWT)
  cliente  ─────────────────────────────────────────►  automanager :8080  (CRUD, login, banco H2)
  (CIO,                                                    ▲   ▲   ▲   ▲
  sistema    GET + Authorization: Bearer <token>           │   │   │   │  token repassado
  parceiro) ──┬──► api-clientes     :8081 ────────────────┘   │   │   │
              ├──► api-funcionarios :8082 ────────────────────┘   │   │
              ├──► api-catalogo     :8083 ────────────────────────┘   │
              ├──► api-vendas       :8084 ────────────────────────────┘
              └──► api-veiculos     :8085 ──► api-vendas  :8084
                                          └─► api-clientes :8081
```

1. O usuário faz login no automanager e recebe um token JWT.
2. Ele chama um micro-serviço com o token no cabeçalho `Authorization`.
3. O micro-serviço confere a assinatura e a validade do token com o segredo compartilhado e verifica se o perfil pode usar a API.
4. Para buscar os dados, o micro-serviço repassa o **mesmo token** ao serviço seguinte. Assim, o automanager também autentica e autoriza o usuário, e um token revogado (credencial inativada, usuário excluído) para de funcionar em toda a cadeia.

## Como executar

É necessário ter JDK 17 ou superior e a variável `JAVA_HOME` apontando para a pasta do JDK. O Maven Wrapper está incluído; a primeira execução precisa de internet para baixar as dependências.

### Tudo de uma vez (recomendado)

Na pasta do repositório, dê dois cliques em `iniciar.cmd` ou execute no PowerShell:

```powershell
.\iniciar.ps1
```

No Linux:

```bash
./iniciar.sh
```

O script compila os seis projetos, gera um segredo JWT aleatório, inicia o automanager e os cinco micro-serviços com esse segredo e grava os registros na pasta `logs`. Aguarde uns 15 segundos até todos subirem. Para encerrar, pressione Enter no PowerShell ou `Ctrl+C` no Linux.

### Com Docker

```powershell
$env:AUTOMANAGER_JWT_SEGREDO = "um-segredo-longo-com-pelo-menos-32-caracteres"
docker compose up --build
```

No Linux, use `export AUTOMANAGER_JWT_SEGREDO=...`. Cada serviço vira um container, e os micro-serviços se encontram pelo nome (`http://automanager:8080`, `http://api-vendas:8084`). O banco do automanager fica no volume `automanager-dados`. Para encerrar e apagar o volume: `docker compose down -v`.

### Um serviço por vez (Eclipse ou terminal)

Os micro-serviços precisam do **mesmo segredo** do automanager para validar os tokens. Defina a variável `AUTOMANAGER_JWT_SEGREDO` (pelo menos 32 caracteres) em cada terminal ou na configuração de execução do Eclipse (*Run Configurations > Environment*). Sem ela, o micro-serviço não inicia e informa o motivo.

```powershell
$env:AUTOMANAGER_JWT_SEGREDO = "um-segredo-longo-com-pelo-menos-32-caracteres"
.\mvnw.cmd -DskipTests package
java -jar automanager\target\automanager-0.0.1-SNAPSHOT.jar
java -jar microservicos\api-clientes\target\api-clientes.jar
# ... e assim para api-funcionarios, api-catalogo, api-vendas e api-veiculos, cada um em um terminal
```

No Eclipse, importe a pasta como *Existing Maven Projects*: aparecem o agregador, o `automanager`, o `comum` e as cinco APIs. Execute a classe `*Application` de cada uma.

### Configuração

| Variável de ambiente | Padrão | Uso |
|---|---|---|
| `AUTOMANAGER_JWT_SEGREDO` | — | Segredo que assina (automanager) e confere (micro-serviços) os tokens. Obrigatório nos micro-serviços. |
| `AUTOMANAGER_URL` | `http://localhost:8080` | Endereço do automanager, usado pelas quatro APIs que o consultam. |
| `API_VENDAS_URL` | `http://localhost:8084` | Endereço da `api-vendas`, usado pela `api-veiculos`. |
| `API_CLIENTES_URL` | `http://localhost:8081` | Endereço da `api-clientes`, usado pela `api-veiculos`. |
| `MICROSERVICO_PERFIS` | `ADMINISTRADOR,GERENTE` | Perfis que podem usar os micro-serviços. |

Cada micro-serviço espera até 3 segundos para conectar e até 15 segundos pela resposta do serviço que consulta (`microservico.http.tempo-conexao` e `microservico.http.tempo-resposta`).

## Autenticação e autorização

O login continua no automanager (detalhes em [automanager/README.md](automanager/README.md#autenticação)):

```powershell
$login = Invoke-RestMethod -Method Post -Uri http://localhost:8080/login -ContentType "application/json" `
  -Body '{"nomeUsuario":"teresagerente","senha":"123456"}'
$cabecalho = @{ Authorization = "Bearer $($login.token)" }
Invoke-RestMethod -Uri http://localhost:8081/empresas/1/clientes -Headers $cabecalho
```

No Linux:

```bash
TOKEN=$(curl -s -X POST localhost:8080/login -H 'Content-Type: application/json' \
  -d '{"nomeUsuario":"teresagerente","senha":"123456"}' | sed 's/.*"token":"\([^"]*\)".*/\1/')
curl -H "Authorization: Bearer $TOKEN" localhost:8081/empresas/1/clientes
```

Desde a ATVV, o token também traz o ID (`uid`) e os perfis (`perfis`) do usuário. Assim, cada micro-serviço autoriza a requisição sem consultar o banco.

- **Autenticação:** sem token, com token adulterado, assinado com outro segredo ou expirado, o micro-serviço responde `401` sem chamar ninguém.
- **Autorização:** as APIs são para a direção e para os sistemas integrados, então só os perfis `ADMINISTRADOR` e `GERENTE` têm acesso. Vendedores, clientes e fornecedores recebem `403`.
- **Dupla checagem:** o automanager confere o token repassado e aplica as próprias permissões. Se a credencial foi inativada depois do login, o automanager responde `401`, e o micro-serviço repassa esse `401`.
- `GET /` de cada micro-serviço é público e descreve as rotas.

Usuários de exemplo (senha `123456`): `admin` (administrador), `teresagerente` (gerente), `dompedrovendedor` (vendedor, recebe 403) e `dompedrocliente` (cliente, recebe 403).

## APIs

Todas as rotas usam GET e respondem `application/json`. A empresa de exemplo "Car service toyota ltda" tem ID 1. Toda resposta começa com a identificação da empresa:

```json
"empresa": { "id": 1, "razaoSocial": "Car service toyota ltda", "nomeFantasia": "Car service manutencao veicular", "cadastro": "2026-12-06T20:35:03.089-03:00" }
```

### Clientes — GET :8081/empresas/{empresaId}/clientes

Clientes associados à empresa, em ordem alfabética.

```json
{
  "empresa": { "id": 1, "razaoSocial": "Car service toyota ltda", "...": "..." },
  "total": 1,
  "clientes": [
    {
      "id": 5,
      "nome": "Pedro Alcantara de Braganca e Bourbon",
      "nomeSocial": "Dom Pedro cliente",
      "perfis": ["CLIENTE"],
      "documentos": [{ "id": 4, "tipo": "CPF", "numero": "12584698533", "dataEmissao": "2026-12-06" }],
      "telefones": [],
      "emails": [{ "id": 4, "endereco": "c@c.com" }],
      "endereco": { "id": 6, "estado": "Sao Paulo", "cidade": "Sao Jose dos Campos", "bairro": "Centro",
                    "rua": "Av. Dr. Nelson D'Avila", "numero": "00", "codigoPostal": "12245-070" }
    }
  ]
}
```

### Funcionários — GET :8082/empresas/{empresaId}/funcionarios

Usuários da empresa com perfil `GERENTE` ou `VENDEDOR`, com os mesmos campos dos clientes. Quem é gerente e vendedor aparece uma vez, com os dois perfis. Use `?perfil=GERENTE` ou `?perfil=VENDEDOR` para filtrar; outro valor retorna `400`.

```json
{ "empresa": { "...": "..." }, "total": 2, "funcionarios": [ { "id": 3, "nome": "...", "perfis": ["VENDEDOR"], "documentos": [], "...": "..." } ] }
```

### Catálogo — GET :8083/empresas/{empresaId}/catalogo

Mercadorias e serviços disponíveis para venda. Uma mercadoria está disponível quando tem estoque (quantidade maior que zero) e não passou da validade. Com `?todas=true`, a lista também traz as indisponíveis, marcadas com `"disponivel": false`.

```json
{
  "empresa": { "...": "..." },
  "data": "2026-12-06",
  "totalMercadorias": 1,
  "totalServicos": 3,
  "mercadorias": [
    { "id": 1, "nome": "Roda de liga leve modelo toyota etios", "descricao": "Roda de liga leve original...",
      "valor": 300.0, "quantidade": 30, "cadastro": "2026-12-06T20:35:03.51-03:00",
      "fabricacao": "2026-10-06", "validade": "2031-12-06", "fornecedorId": 4, "disponivel": true }
  ],
  "servicos": [
    { "id": 2, "nome": "Alinhamento de rodas", "descricao": "Alinhamento das rodas do carro", "valor": 50.0,
      "cadastro": "2026-12-06T20:35:03.525-03:00" }
  ]
}
```

### Vendas — GET :8084/empresas/{empresaId}/vendas?inicio=AAAA-MM-DD&fim=AAAA-MM-DD

Serviços e peças vendidos no período. `inicio` e `fim` são datas inclusivas no horário de Brasília. Sem `inicio`, a busca começa na primeira venda; sem `fim`, vai até hoje. `inicio` depois de `fim` ou data em outro formato retornam `400`.

`itensVendidos` resume o período: em quantas vendas cada mercadoria ou serviço apareceu e quanto rendeu, do mais vendido para o menos vendido. `vendas` traz cada venda, da mais antiga para a mais recente.

```json
{
  "empresa": { "...": "..." },
  "periodo": { "inicio": "2026-12-01", "fim": "2026-12-31" },
  "quantidadeVendas": 2,
  "valorTotal": 780.0,
  "itensVendidos": {
    "mercadorias": [{ "id": 1, "nome": "Roda de liga leve modelo toyota etios", "quantidade": 2, "valorTotal": 600.0 }],
    "servicos": [
      { "id": 2, "nome": "Alinhamento de rodas", "quantidade": 2, "valorTotal": 100.0 },
      { "id": 1, "nome": "Troca de rodas", "quantidade": 1, "valorTotal": 50.0 },
      { "id": 3, "nome": "Balanceamento de rodas", "quantidade": 1, "valorTotal": 30.0 }
    ]
  },
  "vendas": [
    {
      "id": 1, "identificacao": "1234698745", "cadastro": "2026-12-06T20:35:03.6-03:00",
      "cliente": { "id": 5, "nome": "Pedro Alcantara de Braganca e Bourbon" },
      "funcionario": { "id": 3, "nome": "Pedro Alcantara de Braganca e Bourbon" },
      "veiculo": { "id": 1, "placa": "ABC-0000", "modelo": "corolla-cross", "tipo": "SUV" },
      "mercadorias": [{ "id": 1, "nome": "Roda de liga leve modelo toyota etios", "valor": 300.0 }],
      "servicos": [{ "id": 1, "nome": "Troca de rodas", "valor": 50.0 }, { "id": 2, "nome": "Alinhamento de rodas", "valor": 50.0 }],
      "valorTotal": 400.0
    }
  ]
}
```

### Veículos — GET :8085/empresas/{empresaId}/veiculos

Veículos que passaram por atendimento na empresa, ou seja, que aparecem em alguma venda dela. Aceita os mesmos `inicio` e `fim` da `api-vendas`. A lista começa pelo veículo atendido mais recentemente.

Para montar a resposta, a `api-veiculos`:

1. chama `GET /empresas/{id}/vendas` na **api-vendas** e agrupa as vendas por veículo;
2. chama `GET /empresas/{id}/clientes` na **api-clientes** para trazer o cadastro completo do proprietário (só quando há veículos);
3. repassa o token do usuário nas duas chamadas.

```json
{
  "empresa": { "...": "..." },
  "periodo": {},
  "total": 1,
  "veiculos": [
    {
      "id": 1, "placa": "ABC-0000", "modelo": "corolla-cross", "tipo": "SUV",
      "proprietario": { "id": 5, "nome": "Pedro Alcantara de Braganca e Bourbon", "nomeSocial": "Dom Pedro cliente",
                        "documentos": [ "..." ], "telefones": [ "..." ], "emails": [ "..." ], "endereco": { "...": "..." } },
      "quantidadeAtendimentos": 2,
      "primeiroAtendimento": "2026-12-06T20:37:27.914-03:00",
      "ultimoAtendimento": "2026-12-06T20:37:27.954-03:00",
      "valorTotal": 780.0,
      "atendimentos": [
        { "vendaId": 1, "identificacao": "1234698745", "data": "2026-12-06T20:37:27.914-03:00", "valor": 400.0 },
        { "vendaId": 2, "identificacao": "1234698749", "data": "2026-12-06T20:37:27.954-03:00", "valor": 380.0 }
      ]
    }
  ]
}
```

Se o proprietário já não estiver associado à empresa, ele aparece só com o ID e o nome que constam na venda.

## Respostas e erros

- `200`: consulta realizada. Uma empresa sem registros retorna listas vazias e total 0.
- `400`: parâmetro inválido (período invertido, data fora do formato `AAAA-MM-DD`, perfil desconhecido, ID não numérico).
- `401`: sem token, token inválido ou expirado, ou token recusado pelo automanager.
- `403`: o perfil do usuário não pode usar os micro-serviços.
- `404`: empresa inexistente.
- `502`: o serviço consultado respondeu com erro inesperado.
- `503`: o serviço consultado não respondeu (por exemplo, o automanager está fora do ar).

Os erros usam `application/problem+json`. Quando o erro veio de outro serviço, o campo `servico` diz qual:

```json
{ "type": "about:blank", "title": "Not Found", "status": 404, "detail": "Empresa nao encontrada",
  "instance": "/empresas/99/veiculos", "servico": "api-vendas" }
```

## Mudanças no automanager

O enunciado permite alterar o automanager. As mudanças foram só as necessárias para as APIs:

- **Token com perfis:** o JWT passou a levar `uid` e `perfis`, para os micro-serviços autorizarem sem consultar o banco. O automanager continua recarregando o usuário do banco a cada requisição.
- **Vendas por período:** `GET /vendas` aceita `inicio` e `fim` (datas inclusivas) além dos filtros da ATVIV. O filtro é feito na consulta ao banco.
- **Data de cadastro dos serviços:** `Servico` ganhou o campo `cadastro`, preenchido no cadastro, como já acontecia com mercadorias e empresas.
- **Tipo do veículo na venda:** o resumo da venda traz o `tipo` do veículo (SUV, HATCH...), usado pela `api-veiculos`.
- **Fuso horário:** a aplicação usa o horário de Brasília mesmo em servidores ou containers em UTC. Sem isso, datas gravadas e limites de período podiam mudar de dia.
- **Porta 8080**, que deixa as portas 8081 a 8085 para os micro-serviços, e banco em `dados/automanager-atvv`.

O restante (CRUD, HATEOAS, perfis e permissões) está documentado em [automanager/README.md](automanager/README.md).

## Decisões

Em relação ao exemplo do professor:

- **Autenticação e autorização:** o exemplo não tem segurança. Aqui cada micro-serviço valida o JWT emitido pelo automanager e restringe o acesso por perfil.
- **Validação local e repasse do token:** a assinatura é conferida no próprio micro-serviço, com o segredo compartilhado. Assim, um token inválido é recusado sem gerar tráfego. O token também é repassado ao automanager, que confere de novo e aplica as permissões dele. O token não é trocado por outra credencial no caminho.
- **Cliente HTTP:** o exemplo usa `RestTemplate` sem tratamento de erro e responde `302 FOUND` nas consultas. Aqui o cliente é o `RestClient` do Spring 6, com tempo limite. As consultas respondem `200`, e os erros dos outros serviços viram respostas claras (404, 401, 502, 503) em vez de `500`.
- **Spring Boot 3:** o exemplo usa Spring Boot 2.7; o projeto segue o Spring Boot 3.5 e Java 17 da ATVIV.
- **Módulo `comum`:** a validação do JWT, o cliente HTTP, o tratamento de erros e os modelos de empresa e pessoa estão em uma biblioteca usada pelas cinco APIs, para não repetir esse código cinco vezes. Cada API continua sendo um executável independente, com porta e processo próprios.
- **Contratos próprios:** a `api-veiculos` lê as respostas da `api-vendas` e da `api-clientes` com classes próprias, que só têm os campos de que ela precisa. Assim, campos novos nas outras APIs não a quebram.
- **Sem HATEOAS nos micro-serviços:** as APIs são de leitura para integração, com uma rota cada, e devolvem JSON simples. O automanager mantém o HATEOAS da ATVIII.
- **Agregador Maven:** o `pom.xml` da raiz compila e testa os sete módulos com um único `mvnw verify`.

### Limites

- **Segredo compartilhado:** todos os serviços conhecem o segredo que assina os tokens. Um micro-serviço comprometido poderia emitir tokens. Uma evolução seria assinar com chave assimétrica (RS256), em que só o automanager tem a chave privada.
- **Sem descoberta de serviços nem gateway:** os endereços são fixos e configurados por variável de ambiente. Não há Eureka, gateway, balanceamento ou *circuit breaker*.
- **Chamadas em sequência:** a `api-veiculos` consulta a `api-vendas` e depois a `api-clientes`. Se uma delas cair, a resposta é um erro, não um resultado parcial.
- **Permissões por empresa:** como na ATVIV, um gerente consulta todas as empresas, não só a dele.
- **Valores históricos:** o valor de cada item vendido é o valor atual do catálogo (limite herdado da ATVIV).
- **HTTPS:** os serviços rodam em HTTP. Em produção, o token precisa trafegar por HTTPS.

## Organização

```
pom.xml                    agregador Maven (mvnw verify compila e testa tudo)
iniciar.cmd / .ps1 / .sh   inicia os seis serviços com um segredo JWT aleatório
Dockerfile, docker-compose.yml
automanager/               sistema central da ATVIV (CRUD, login, banco H2), porta 8080
microservicos/
  comum/                   biblioteca: FiltroJwt, SegurancaMicroservico, ClienteServico, TratadorErros, modelos
  api-clientes/            :8081  ClienteControle
  api-funcionarios/        :8082  FuncionarioControle
  api-catalogo/            :8083  CatalogoControle
  api-vendas/              :8084  VendaControle
  api-veiculos/            :8085  VeiculoControle (compõe api-vendas e api-clientes)
```

## Testes

`.\mvnw.cmd verify` (ou `./mvnw verify`) executa 41 testes:

- **automanager (21):** os 18 da ATVIV e `IntegracaoTests`, que cobre os perfis no token, o filtro de vendas por período (inclusive limites de dia e período invertido), a data de cadastro dos serviços e o tipo do veículo na venda.
- **Micro-serviços (20):** cada API sobe com um servidor HTTP falso no lugar do automanager ou dos outros micro-serviços (`ServidorFalso`, no módulo `comum`). Os testes conferem:
  - a resposta montada e o repasse do token em todas as chamadas;
  - o `401` sem token, com token adulterado, de outra chave ou expirado, e o `403` para vendedor, cliente e usuário sem perfil;
  - o repasse de `404` e `401`, o `502` para erro inesperado e o `503` com o automanager fora do ar;
  - a recusa a iniciar sem o segredo JWT;
  - as regras de cada API: funcionários sem repetição e filtro por perfil; mercadorias sem estoque ou vencidas fora do catálogo; resumo dos itens vendidos e validação do período; veículos agrupados com proprietário vindo da `api-clientes`, sem consultar o automanager.

### Roteiro para conferir

1. Execute `iniciar.cmd` e aguarde os serviços subirem.
2. Abra http://localhost:8081/ (público) para ver a descrição da `api-clientes`. Acesse http://localhost:8081/empresas/1/clientes sem token e confira o `401`.
3. Faça login como `teresagerente` e consulte as cinco APIs da empresa 1. Na `api-vendas`, use o dia de hoje como período e confira as duas vendas de exemplo (R$ 400,00 e R$ 380,00). Depois use `inicio=2020-01-01&fim=2020-12-31` e confira a lista vazia.
4. Faça login como `dompedrovendedor` e confira o `403` em qualquer API.
5. Consulte a empresa 99 na `api-veiculos` e confira o `404` vindo da `api-vendas`.
6. Com Docker, encerre só o automanager (`docker compose stop automanager`) e consulte qualquer API: a resposta é `503`.
