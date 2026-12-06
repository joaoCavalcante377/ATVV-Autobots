# automanager

> Documentação do sistema central, herdada da ATVIV. Na ATVV ele passou a rodar na porta **8080** e ganhou as mudanças descritas em [Mudanças da ATVV](../README.md#mudanças-no-automanager). Os micro-serviços estão no [README principal](../README.md).

Continuação da ATVIII com a "atualização de segurança" do automanager. A API passa a exigir **autenticação** e a aplicar **autorização** por perfil, usando **JSON Web Token (JWT)**:

- login com nome de usuário e senha em `POST /login`, que devolve um token JWT assinado;
- todas as rotas, exceto a raiz `/` e o login, exigem o cabeçalho `Authorization: Bearer <token>`;
- os perfis **administrador**, **gerente**, **vendedor** e **cliente** seguem a Tabela 1 do enunciado;
- a sessão não fica no servidor: cada requisição é validada pelo token.

O restante da ATVIII continua igual: empresas, usuários, veículos, mercadorias, serviços, vendas e credenciais, com CRUD completo e HATEOAS (HAL e HAL-FORMS). O projeto foi desenvolvido com Java, Spring Boot, Spring Security, Spring Data JPA, Spring HATEOAS, H2 e a biblioteca jjwt.

A estrutura de segurança segue o modelo do professor ([atviv-autobots-microservico-spring](https://github.com/gerson-pn/atviv-autobots-microservico-spring)): pacotes `jwt`, `filtros`, `adaptadores` e a configuração `Seguranca`. As mudanças em relação a esse código estão em [Decisões](#decisões).

## Como executar

É necessário ter JDK 17 ou superior e a variável `JAVA_HOME` apontando para a pasta do JDK. O Maven Wrapper está incluído; a primeira execução precisa de internet para baixar as dependências.

Dentro da pasta `automanager`, execute no PowerShell (ou dê dois cliques em `iniciar.cmd`):

```powershell
.\mvnw.cmd spring-boot:run
```

No Linux:

```bash
./mvnw spring-boot:run
```

A porta configurada é **8080**. Para escolher outra porta:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=8090"
```

Acesse http://localhost:8080/ para descobrir os links da API. Mantenha o terminal aberto; para encerrar, pressione `Ctrl+C`.

Para executar os testes e gerar o JAR:

```powershell
.\mvnw.cmd clean verify
java -jar target/automanager-0.0.1-SNAPSHOT.jar
```

O banco H2 fica na pasta `dados` (arquivo `automanager-atvv`) e mantém os registros entre execuções.

### Configuração de segurança

| Propriedade | Variável de ambiente | Padrão | Uso |
|---|---|---|---|
| `automanager.jwt.segredo` | `AUTOMANAGER_JWT_SEGREDO` | vazio | Segredo que assina os tokens (HS512). Precisa ter pelo menos 32 caracteres. |
| `automanager.jwt.duracao` | — | `3600000` | Validade do token em milissegundos (1 hora). |
| `automanager.administrador.usuario` | — | `admin` | Login do administrador criado no primeiro uso. |
| `automanager.administrador.senha` | `AUTOMANAGER_ADMIN_SENHA` | `123456` | Senha desse administrador. |

Sem `AUTOMANAGER_JWT_SEGREDO`, a aplicação gera um segredo aleatório a cada inicialização. Ela funciona normalmente, mas os tokens emitidos antes de reiniciar deixam de valer e é preciso fazer login de novo. Para manter os tokens entre reinícios:

```powershell
$env:AUTOMANAGER_JWT_SEGREDO = "um-segredo-longo-com-pelo-menos-32-caracteres"
.\mvnw.cmd spring-boot:run
```

O segredo não fica no repositório.

### Dados de exemplo

Na primeira execução, com o banco vazio, a aplicação cadastra:

- o **administrador** inicial (`admin` / `123456`), sempre que não houver nenhum usuário `ADMINISTRADOR`;
- os dados do exemplo do professor, adaptados, com um usuário de cada perfil.

| Usuário | Perfil | Login | Senha |
|---|---|---|---|
| Administrador | `ADMINISTRADOR` | `admin` | `123456` |
| Teresa Cristina | `GERENTE` | `teresagerente` | `123456` |
| Dom Pedro | `VENDEDOR` | `dompedrovendedor` | `123456` |
| Dom Pedro cliente | `CLIENTE` | `dompedrocliente` | `123456` |
| Componentes varejo de partes automotivas | `FORNECEDOR` | `dompedrofornecedor` | `123456` |

Também são cadastradas as empresas "Car service toyota ltda" e "Auto center volkswagen ltda", um Corolla Cross, uma roda de liga leve, quatro serviços e duas vendas feitas pelo vendedor Dom Pedro ao cliente Dom Pedro. Para iniciar só com o administrador, use `--automanager.dados-exemplo=false` ou apague a pasta `dados`.

**Troque as senhas padrão** antes de usar a aplicação fora do ambiente de desenvolvimento.

## Autenticação

### Login — POST /login

```json
{ "nomeUsuario": "admin", "senha": "123456" }
```

Resposta `200`. O token vem no cabeçalho `Authorization` e também no corpo:

```json
{
  "tipo": "Bearer",
  "token": "eyJhbGciOiJIUzUxMiJ9.eyJzdWIiOiJhZG1pbiIsImlhdCI6...",
  "expiracao": "2026-11-22T04:33:29.259-03:00",
  "usuarioId": 1,
  "nome": "Administrador",
  "perfis": ["ADMINISTRADOR"]
}
```

O nome de usuário não diferencia maiúsculas de minúsculas. Senha errada, usuário inexistente ou credencial inativa retornam `401`, com a mesma mensagem para não revelar qual dado estava errado. Cada login bem-sucedido atualiza o `ultimoAcesso` da credencial.

### Usando o token

Envie o token em todas as outras requisições:

```
Authorization: Bearer eyJhbGciOiJIUzUxMiJ9...
```

No PowerShell:

```powershell
$login = Invoke-RestMethod -Method Post -Uri http://localhost:8080/login -ContentType "application/json" `
  -Body '{"nomeUsuario":"admin","senha":"123456"}'
$cabecalho = @{ Authorization = "Bearer $($login.token)" }
Invoke-RestMethod -Uri http://localhost:8080/usuarios/eu -Headers $cabecalho
```

No Linux:

```bash
TOKEN=$(curl -s -X POST localhost:8080/login -H 'Content-Type: application/json' \
  -d '{"nomeUsuario":"admin","senha":"123456"}' | sed 's/.*"token":"\([^"]*\)".*/\1/')
curl -H "Authorization: Bearer $TOKEN" localhost:8080/usuarios/eu
```

`GET /usuarios/eu` devolve o cadastro de quem está autenticado.

### Como o token é validado

- O token é assinado com HMAC-SHA512 e traz o nome de usuário (`sub`), a emissão (`iat`), a expiração (`exp`) e, desde a ATVV, o ID (`uid`) e os perfis (`perfis`) do usuário, usados pelos micro-serviços.
- Token adulterado, assinado com outro segredo ou expirado retorna `401`.
- A cada requisição o usuário é recarregado do banco. Por isso, perfis alterados valem na hora, e uma credencial inativada ou um usuário excluído perde o acesso imediatamente, mesmo com token ainda dentro da validade.
- Só credenciais `USUARIO_SENHA` fazem login. Credenciais `CODIGO_BARRA` continuam cadastráveis, mas não autenticam na API.

## Perfis e permissões

Os perfis seguem a Tabela 1 do enunciado:

| Perfil | Pode |
|---|---|
| `ADMINISTRADOR` | Todas as operações de CRUD, inclusive adicionar e remover administradores. |
| `GERENTE` | CRUD de usuários gerentes, vendedores e clientes (e fornecedores). CRUD de mercadorias, serviços e vendas. |
| `VENDEDOR` | CRUD de usuários clientes. Leitura de mercadorias e serviços. Registrar vendas feitas por ele mesmo e ler essas vendas. |
| `CLIENTE` | Ler o próprio cadastro. Ler as vendas das quais foi o consumidor. |
| `FORNECEDOR` | Perfil de cadastro, que não está na tabela: identifica quem fornece mercadorias. Só lê o próprio cadastro. |

Um usuário pode ter mais de um perfil; as permissões se somam.

### Como cada regra foi aplicada

**Usuários e seus dados.** "CRUD sobre usuários de um perfil" vale para o usuário e tudo o que pertence a ele: telefones, endereço, documentos, e-mails, credenciais e veículos.

- Só é possível gerenciar um usuário quando **todos** os perfis dele são gerenciáveis por quem faz a requisição. Um vendedor gerencia quem é só cliente. Se o cliente também for vendedor, ele já não gerencia.
- Só é possível **atribuir** perfis gerenciáveis. Um gerente não cria administradores nem promove um cliente a administrador. Um vendedor não transforma um cliente em vendedor.
- Qualquer usuário autenticado lê o próprio cadastro e os próprios dados.
- `GET /usuarios` e as demais listagens mostram só os registros que o usuário pode ler.

**Associação a empresas.** `PUT` e `DELETE /empresas/{id}/usuarios/{usuarioId}` exigem poder gerenciar o usuário. Assim, um vendedor associa clientes, e um gerente associa vendedores.

**Empresas.** O cadastro, a alteração e a exclusão de empresas, e de seus telefones e endereço, ficam com o administrador. Gerentes e vendedores leem as empresas, porque precisam delas para registrar mercadorias e vendas.

**Mercadorias e serviços.** O administrador e o gerente fazem o CRUD. O vendedor só lê.

**Vendas.**

- O administrador e o gerente fazem o CRUD de qualquer venda.
- O vendedor registra vendas em que ele é o `funcionarioId` e lê apenas as vendas que registrou. Não altera nem exclui vendas.
- O cliente lê apenas as vendas em que é o `clienteId`.
- O funcionário de uma venda precisa ter o perfil `VENDEDOR` ou `GERENTE`.

**Último administrador.** Não é possível excluir o último administrador nem retirar dele o perfil `ADMINISTRADOR`; a tentativa retorna `409`. Assim o sistema nunca fica sem quem gerencie administradores.

### Resumo por rota

| Rota | `ADMINISTRADOR` | `GERENTE` | `VENDEDOR` | `CLIENTE` |
|---|---|---|---|---|
| `GET /` e `POST /login` | público | público | público | público |
| `GET /usuarios/eu` | sim | sim | sim | sim |
| `/usuarios` e dados pessoais | todos | gerentes, vendedores, clientes e fornecedores | clientes; leitura de si mesmo | leitura de si mesmo |
| `GET /empresas` | sim | sim | sim | não |
| `POST`, `PUT`, `DELETE /empresas` | sim | não | não | não |
| `GET /mercadorias`, `GET /servicos` | sim | sim | sim | não |
| `POST`, `PUT`, `DELETE` de mercadorias e serviços | sim | sim | não | não |
| `GET /vendas` | todas | todas | as que registrou | as compras dele |
| `POST /vendas` | sim | sim | só com `funcionarioId` dele | não |
| `PUT`, `DELETE /vendas` | sim | sim | não | não |
| `/veiculos` | todos | de quem gerencia | de clientes | leitura dos próprios |

## Modelo

| Classe | Conteúdo |
|---|---|
| `Empresa` | Razão social, nome fantasia, data de cadastro, endereço e telefones. Tem usuários associados, mercadorias, serviços e vendas. |
| `Usuario` | Nome, nome social, perfis (`ADMINISTRADOR`, `GERENTE`, `VENDEDOR`, `CLIENTE`, `FORNECEDOR`), endereço, telefones, documentos, e-mails e credenciais. Um usuário pode ter mais de um perfil e estar associado a mais de uma empresa. |
| `Credencial` | Classe abstrata com criação, último acesso e situação (`inativo`). Subclasses: `CredencialUsuarioSenha` (nome de usuário e senha, usada no login) e `CredencialCodigoBarra` (código do crachá). |
| `Documento` | Tipo (`CPF`, `CNPJ`, `RG`, `CNH`, `PASSAPORTE`), número único e data de emissão. |
| `Telefone`, `Email`, `Endereco` | Dados de contato. Telefones e endereço podem pertencer a um usuário ou a uma empresa. |
| `Veiculo` | Tipo (`HATCH`, `SEDA`, `SUV`, `PICKUP`, `SW`), modelo, placa única e proprietário (cliente). |
| `Mercadoria` | Nome, descrição, quantidade, valor, datas de fabricação, validade e cadastro, empresa e fornecedor opcional. |
| `Servico` | Nome, descrição, valor e empresa. |
| `Venda` | Identificação única, data, empresa, cliente, funcionário (vendedor ou gerente), veículo opcional, mercadorias, serviços e valor total calculado. |

### Regras de negócio

- **Cliente e funcionário da venda:** precisam estar associados à empresa da venda. O cliente precisa ter o perfil `CLIENTE`, e o funcionário, `VENDEDOR` ou `GERENTE`.
- **Itens da venda:** mercadorias e serviços precisam ser da mesma empresa. A venda precisa ter pelo menos um item.
- **Veículo da venda:** é opcional; se informado, precisa pertencer ao cliente.
- **Fornecedor da mercadoria:** precisa ter o perfil `FORNECEDOR` e estar associado à empresa.
- **Proprietário do veículo:** precisa ter o perfil `CLIENTE`.
- **Valores únicos:** número de documento, placa, identificação da venda, nome de usuário e código de barras são únicos. Repetir qualquer um deles retorna 409.
- **Histórico de vendas:** é preservado. Não é possível excluir nada que apareça em uma venda: usuários, veículos, mercadorias e serviços. Também não é possível desassociar o usuário da empresa onde ele participa de vendas, nem remover dele um perfil em uso. Todos esses casos retornam 409.
- **Exclusão de empresa:** remove as vendas, mercadorias e serviços dela; os usuários são apenas desassociados.
- **Exclusão de usuário:** remove os dados pessoais, credenciais e veículos dele.
- **Senhas:** são guardadas somente como hash BCrypt e nunca aparecem nas respostas.

## Rotas

URL base: `http://localhost:8080`. Envie os corpos das requisições com `Content-Type: application/json` e o token no cabeçalho `Authorization`.

| Método e rota | Operação |
|---|---|
| GET `/` | Links para as coleções e para o login. Público. |
| POST `/login` | Login. Público. |
| GET `/usuarios/eu` | Cadastro do usuário autenticado. |

Todo recurso tem as cinco operações:

| Operação | Método e rota |
|---|---|
| Listar | GET `/{coleção}` |
| Consultar | GET `/{coleção}/{id}` |
| Cadastrar | POST `/{coleção}` |
| Atualizar | PUT `/{coleção}/{id}` |
| Excluir | DELETE `/{coleção}/{id}` |

Alguns recursos exigem um parâmetro no cadastro e aceitam filtros na listagem:

| Coleção | Parâmetro obrigatório no POST | Filtros do GET da coleção |
|---|---|---|
| `/empresas` | — | `usuarioId` (empresas do usuário) |
| `/usuarios` | — (`empresaId` opcional já associa o usuário) | `perfil`, `empresaId` |
| `/telefones` | `usuarioId` **ou** `empresaId` | `usuarioId`, `empresaId` |
| `/enderecos` | `usuarioId` **ou** `empresaId` (um endereço por dono) | `usuarioId`, `empresaId` |
| `/documentos` | `usuarioId` | `usuarioId` |
| `/emails` | `usuarioId` | `usuarioId` |
| `/credenciais` | `usuarioId` | `usuarioId` |
| `/veiculos` | `proprietarioId` | `proprietarioId` |
| `/mercadorias` | `empresaId` | `empresaId`, `fornecedorId` |
| `/servicos` | `empresaId` | `empresaId` |
| `/vendas` | `empresaId` | `empresaId`, `clienteId`, `funcionarioId`, `veiculoId` |

Associação de usuários a empresas:

| Método | Rota | Operação |
|---|---|---|
| PUT | `/empresas/{id}/usuarios/{usuarioId}` | Associar usuário existente à empresa. Repetir não duplica. |
| DELETE | `/empresas/{id}/usuarios/{usuarioId}` | Desassociar usuário da empresa. |
| GET | `/usuarios?empresaId={id}` | Usuários da empresa. Combine com `&perfil=VENDEDOR`, por exemplo. |

Um filtro com ID inexistente retorna 404. Um dono existente sem registros retorna uma coleção vazia com 200. As listagens trazem só os registros que o usuário autenticado pode ler.

## Exemplos de JSON

IDs e datas de cadastro são gerados pelo servidor e não devem ser enviados.

### Empresa — POST /empresas

```json
{
  "razaoSocial": "Car service toyota ltda",
  "nomeFantasia": "Car service manutenção veicular",
  "endereco": {
    "estado": "São Paulo", "cidade": "São Paulo", "bairro": "Centro",
    "rua": "Av. São João", "numero": "00", "codigoPostal": "01035-000"
  },
  "telefones": [{ "ddd": "011", "numero": "986454527" }]
}
```

PUT `/empresas/{id}` altera só `razaoSocial` e `nomeFantasia`. Endereço e telefones têm rotas próprias.

### Usuário — POST /usuarios?empresaId={empresaId}

```json
{
  "nome": "Pedro Alcântara de Bragança e Bourbon",
  "nomeSocial": "Dom Pedro",
  "perfis": ["VENDEDOR"],
  "endereco": {
    "estado": "São Paulo", "cidade": "São Paulo", "bairro": "Jardins",
    "rua": "Av. São Gabriel", "numero": "00", "codigoPostal": "01435-001"
  },
  "telefones": [{ "ddd": "011", "numero": "9854633728" }],
  "documentos": [{ "tipo": "CPF", "numero": "856473819229", "dataEmissao": "2020-01-10" }],
  "emails": [{ "endereco": "a@a.com" }]
}
```

Só `nome` e `perfis` são obrigatórios. PUT `/usuarios/{id}` recebe `nome`, `nomeSocial` e `perfis`. Para o usuário conseguir fazer login, cadastre uma credencial `USUARIO_SENHA` para ele.

### Credencial — POST /credenciais?usuarioId={usuarioId}

```json
{ "tipo": "USUARIO_SENHA", "nomeUsuario": "dompedrovendedor", "senha": "123456" }
```

```json
{ "tipo": "CODIGO_BARRA", "codigo": 7891234567895 }
```

A senha precisa ter de 6 a 72 caracteres. No PUT, o `tipo` não pode mudar. A senha pode ser omitida para manter a atual, e `"inativo": true` desativa a credencial e bloqueia o login. A resposta nunca traz a senha:

```json
{ "id": 1, "tipo": "USUARIO_SENHA", "nomeUsuario": "dompedrovendedor", "criacao": "2026-11-22T03:33:29.120-03:00", "ultimoAcesso": "2026-11-22T03:35:02.441-03:00", "inativo": false }
```

### Veículo — POST /veiculos?proprietarioId={clienteId}

```json
{ "tipo": "SUV", "modelo": "corolla-cross", "placa": "ABC-0000" }
```

A placa aceita os formatos antigo (`ABC-1234`) e Mercosul (`ABC1D23`) e é gravada em maiúsculas.

### Mercadoria — POST /mercadorias?empresaId={empresaId}

```json
{
  "nome": "Roda de liga leve modelo toyota etios",
  "descricao": "Roda original de fábrica para modelos hatch",
  "quantidade": 30,
  "valor": 300.00,
  "fabricacao": "2026-09-01",
  "validade": "2031-09-01",
  "fornecedorId": 4
}
```

### Serviço — POST /servicos?empresaId={empresaId}

```json
{ "nome": "Alinhamento de rodas", "descricao": "Alinhamento das rodas do carro", "valor": 50.00 }
```

### Venda — POST /vendas?empresaId={empresaId}

```json
{
  "identificacao": "1234698745",
  "clienteId": 5,
  "funcionarioId": 3,
  "veiculoId": 1,
  "mercadoriaIds": [1],
  "servicoIds": [1, 2]
}
```

`identificacao` e `veiculoId` são opcionais; sem identificação, o servidor gera uma. Um vendedor só pode enviar o próprio ID em `funcionarioId`. A resposta resume a venda e calcula o total:

```json
{
  "id": 1,
  "identificacao": "1234698745",
  "cadastro": "2026-11-22T03:33:29.854-03:00",
  "cliente": { "id": 5, "nome": "Pedro Alcantara de Braganca e Bourbon" },
  "funcionario": { "id": 3, "nome": "Pedro Alcantara de Braganca e Bourbon" },
  "veiculo": { "id": 1, "placa": "ABC-0000", "modelo": "corolla-cross" },
  "mercadorias": [{ "id": 1, "nome": "Roda de liga leve modelo toyota etios", "valor": 300.00 }],
  "servicos": [{ "id": 1, "nome": "Troca de rodas", "valor": 50.00 }, { "id": 2, "nome": "Alinhamento de rodas", "valor": 50.00 }],
  "valorTotal": 400.00,
  "_links": {
    "self": { "href": "http://localhost:8080/vendas/1" },
    "empresa": { "href": "http://localhost:8080/empresas/1" },
    "cliente": { "href": "http://localhost:8080/usuarios/5" },
    "funcionario": { "href": "http://localhost:8080/usuarios/3" },
    "veiculo": { "href": "http://localhost:8080/veiculos/1" }
  }
}
```

PUT `/vendas/{id}` recebe o mesmo corpo e substitui pessoas, veículo e itens. A empresa da venda não muda.

### Documento, telefone, e-mail e endereço

```json
{ "tipo": "CPF", "numero": "12584698533", "dataEmissao": "2020-01-10" }
```

```json
{ "ddd": "011", "numero": "986454527" }
```

```json
{ "endereco": "c@c.com" }
```

O endereço usa os mesmos campos do exemplo de empresa. `informacoesAdicionais` é o único campo opcional.

## HATEOAS

Envie `Accept: application/hal+json` para receber links, ou `Accept: application/prs.hal-forms+json` para receber também os formulários (`_templates`) com método, campos e destino de cada operação.

- A raiz `/` aponta para o `login`, para `eu` e para todas as coleções.
- Cada registro tem `self`, um link para sua coleção e `inicio`.
- Uma empresa aponta para seus usuários, telefones, endereço, mercadorias, serviços e vendas.
- Um usuário aponta para suas empresas, telefones, documentos, e-mails, credenciais e endereço. Conforme o perfil, também aponta para `veiculos` e `compras` (cliente), `vendasRealizadas` (vendedor ou gerente) ou `mercadoriasFornecidas` (fornecedor).
- Telefones, documentos, e-mails, endereços e credenciais apontam para o dono (`usuario` ou `empresa`).
- Mercadorias apontam para `empresa` e `fornecedor`; serviços, para `empresa`; veículos, para `proprietario` e suas `vendas`.
- Vendas apontam para empresa, cliente, funcionário, veículo e cada mercadoria e serviço.

Em HAL-FORMS, o template `default` de um registro é o PUT e `excluir...` é o DELETE. Os cadastros relacionados aparecem com nomes próprios, por exemplo `criarVeiculo`, `criarCredencial` e `criarVenda`, e o `target` já traz o parâmetro do dono. O cadastro de endereço só é oferecido enquanto o dono não tem um.

Os links e formulários são os mesmos para todos os perfis. A permissão é conferida quando a requisição é feita: seguir um link sem permissão retorna `403`.

### Roteiro para conferir

1. Inicie a aplicação e faça GET `/` sem token: a raiz é pública. GET `/usuarios` sem token retorna `401`.
2. Faça login como `dompedrocliente`. GET `/usuarios/eu` e GET `/vendas` mostram o próprio cadastro e as duas compras. GET `/mercadorias` retorna `403`.
3. Faça login como `dompedrovendedor`. Liste as mercadorias, cadastre um cliente e registre uma venda com o seu `funcionarioId`. Tente registrar com o ID de outro funcionário e confira o `403`.
4. Faça login como `teresagerente`. Cadastre uma mercadoria e um vendedor. Tente cadastrar um usuário com perfil `ADMINISTRADOR` e confira o `403`.
5. Faça login como `admin`. Cadastre outro administrador e uma credencial para ele, e faça login com ela.
6. Inative a credencial de um usuário com PUT `/credenciais/{id}` e `"inativo": true`. O token que ele já tinha passa a retornar `401`.

## Respostas

- `200`: consulta, atualização ou login realizados.
- `201`: cadastro criado, com o registro no corpo e a URL dele no cabeçalho `Location`.
- `204`: exclusão ou desassociação realizada, sem corpo.
- `400`: dados inválidos ou regra de negócio violada, como cliente não associado à empresa ou veículo de outro cliente.
- `401`: sem token, token inválido ou expirado, credencial inativa, ou login com dados errados.
- `403`: o perfil do usuário não permite a operação.
- `404`: registro não encontrado.
- `409`: conflito, como valor único repetido, segundo endereço para o mesmo dono, exclusão de registro presente em vendas ou remoção do último administrador.

Os erros usam `application/problem+json`, com `status`, `title` e `detail`; erros de validação incluem `campos`.

## Decisões

Em relação ao código sugerido pelo professor:

- **Spring Boot 3 e Spring Security 6:** o modelo usa Spring Boot 2.7 e `WebSecurityConfigurerAdapter`, que não existe mais no Spring Security 6. A configuração virou um `SecurityFilterChain` em `configuracao/Seguranca`. Os filtros `Autenticador` (login) e `Autorizador` (token em cada requisição) continuam com os mesmos nomes e papéis.
- **Biblioteca JWT:** o modelo usa `jjwt` 0.9.1, que depende de classes removidas do Java 11 em diante e aceita segredos curtos. O projeto usa jjwt 0.12 com HMAC-SHA512. O segredo é convertido em uma chave de 512 bits com SHA-512 e precisa ter pelo menos 32 caracteres.
- **Segredo fora do código:** o modelo deixa o segredo fixo no `application.properties`. Aqui ele vem da variável `AUTOMANAGER_JWT_SEGREDO`; sem ela, a aplicação gera um segredo aleatório.
- **Credenciais:** o modelo tem uma credencial única por usuário. Aqui o login usa as credenciais `CredencialUsuarioSenha` da ATVIII, buscadas por consulta, e não pela varredura de todos os usuários. Credenciais inativas não autenticam.
- **Resposta do login:** além do cabeçalho `Authorization`, como no modelo, o token também vem no corpo, com expiração, ID e perfis do usuário.
- **Perfis:** o modelo usa `ROLE_ADMIN`, `ROLE_GERENTE`, `ROLE_VENDEDOR` e `ROLE_CLIENTE`. Aqui os perfis do usuário são `ADMINISTRADOR`, `GERENTE`, `VENDEDOR`, `CLIENTE` e `FORNECEDOR`, e cada um vira uma autoridade `ROLE_<PERFIL>`. O perfil `FUNCIONARIO` da ATVIII foi substituído por `VENDEDOR` e `GERENTE`.
- **Permissões que dependem do registro:** `@PreAuthorize` com papéis, como no modelo, não resolve regras como "o vendedor lê as próprias vendas" ou "o gerente não gerencia administradores". Essas regras estão no componente `autorizacao/Acesso`, usado nas anotações (`@PreAuthorize("@acesso.podeVerVenda(#id)")`) e no filtro das listagens.
- **Administrador inicial:** o modelo cria um administrador a cada inicialização. Aqui ele só é criado quando não existe nenhum administrador, e o último administrador não pode ser removido.
- **Rotas públicas:** o modelo deixa públicos `/cadastrar-usuario` e `/obter-usuarios`. Aqui só a raiz e o login são públicos; cadastrar usuários exige permissão sobre o perfil cadastrado.

### Limites

- **Lojas:** as permissões não são separadas por empresa. Um gerente gerencia mercadorias, serviços e vendas de todas as empresas, e um vendedor gerencia clientes de todas elas.
- **Revogação de token:** não há logout nem lista de tokens revogados. Trocar a senha não invalida os tokens já emitidos; para cortar o acesso na hora, inative a credencial ou exclua o usuário. Os tokens expiram em 1 hora.
- **Tentativas de login:** não há limite de tentativas nem bloqueio por senha errada.
- **HTTPS:** a aplicação roda em HTTP. Em produção, o token e a senha precisam trafegar por HTTPS.
- **Estoque:** vender não altera a quantidade da mercadoria. A venda referencia o item do catálogo sem quantidade por item.
- **Valor da venda:** o total é calculado com os valores atuais dos itens. Alterar o preço de uma mercadoria muda o total das vendas antigas que a contêm.

## Organização

- `entidades` e `enumeracoes`: modelo persistido.
- `requisicoes`: dados aceitos nos cadastros, atualizações e login, com validação.
- `repositorios`: consultas.
- `servicos`: regras de negócio e transações.
- `controles`: rotas, códigos HTTP, permissões (`@PreAuthorize`) e tratamento de erros.
- `representacoes`: links e formulários HATEOAS e as respostas de venda, credencial e login.
- `configuracao`: HAL/HAL-FORMS, segurança, administrador inicial e dados de exemplo.
- `jwt`: geração e validação dos tokens (`ProvedorJwt`, `GeradorJwt`, `AnalisadorJwt`, `ValidadorJwt`).
- `filtros`: login (`Autenticador`), leitura do token (`Autorizador`) e respostas 401 e 403.
- `adaptadores`: ligação entre o usuário do sistema e o Spring Security (`UserDetailsImpl`, `UserDetailsServiceImpl`).
- `autorizacao`: regras de permissão por perfil (`Acesso`).

## Testes

`.\mvnw.cmd test` executa 21 testes com H2 em memória (os 18 da ATVIV e os 3 de `IntegracaoTests`, da ATVV):

- `AutomanagerApplicationTests`: inicialização da aplicação.
- `AutomanagerApiTests`: os nove cenários de ponta a ponta da ATVIII, agora autenticados como administrador.
- `SegurancaTests`: sete cenários de autenticação e autorização:
  - login com token JWT, registro do último acesso e recusa de senha errada, usuário inexistente e corpo inválido;
  - rotas protegidas sem token, com token adulterado, de outra chave ou expirado;
  - perda de acesso ao inativar a credencial ou excluir o usuário;
  - permissões do administrador e proteção do último administrador;
  - permissões do gerente, sem acesso a administradores;
  - permissões do vendedor: clientes, leitura do catálogo e vendas próprias;
  - permissões do cliente e do fornecedor: só o próprio cadastro e as próprias compras.
- `DadosExemploTests`: o administrador e os dados de exemplo são cadastrados uma única vez, e as vendas totalizam R$ 400,00 e R$ 380,00.
