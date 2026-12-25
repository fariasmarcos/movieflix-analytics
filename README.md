# MovieFlix Analytics

[![ci-cd](https://github.com/fariasmarcos/movieflix-analytics/actions/workflows/ci-cd.yml/badge.svg)](https://github.com/fariasmarcos/movieflix-analytics/actions/workflows/ci-cd.yml)

Projeto final da turma 1751: uma aplicação para cadastrar e avaliar filmes, com um fluxo de dados
Data Lake → Data Warehouse → Data Mart que transforma as avaliações em respostas de negócio.

**Imagem publicada:** [fariasmarcos/movieflix](https://hub.docker.com/r/fariasmarcos/movieflix) no Docker Hub

## Arquitetura

```mermaid
flowchart LR
    U[Navegador ou curl] -->|localhost:8080| N[Nginx<br/>proxy reverso]
    N --> A[Aplicação<br/>Java 21 + Spring Boot]
    A -->|cadastros e notas| DW
    A -->|consultas| MART
    L[Data Lake<br/>datalake/raw/*.csv] --> E[ETL<br/>Java + JDBC]
    E --> DW
    subgraph PG[PostgreSQL]
        DW[schema dw<br/>tabelas tratadas] --> MART[schema mart<br/>views]
    end
```

| Peça | Papel |
|---|---|
| **Nginx** | Única porta aberta (`8080`); encaminha os pedidos à aplicação |
| **Aplicação** | Tela web e API REST de filmes, avaliações e resultados |
| **ETL** | Mesma imagem da aplicação, executada uma vez com o perfil `etl` |
| **Flyway** | Cria e versiona schemas, tabelas e views ([migrações](src/main/resources/db/migration)) |
| **PostgreSQL** | Guarda o Data Warehouse (`dw`) e o Data Mart (`mart`) |

O Docker Compose sobe tudo nesta ordem: banco saudável → ETL termina com sucesso → aplicação saudável → Nginx.

## Como executar

Só é preciso ter o Docker. Nenhuma chave ou configuração é necessária.

```
docker compose up -d --build
```

Acesse <http://localhost:8080>: a tela permite cadastrar filmes, dar notas e ver os resultados do Data Mart. Para usar a imagem do Docker Hub em vez de compilar (PowerShell):

```powershell
$env:MOVIEFLIX_IMAGE = "fariasmarcos/movieflix:latest"
docker compose pull app
docker compose up -d --no-build
```

`docker compose down` para tudo e mantém os dados; `docker compose down -v` também **apaga** o banco.

### API

| Método e caminho | O que faz |
|---|---|
| `GET /filmes` | Lista os filmes com nota média e total de avaliações |
| `POST /filmes` | Cadastra: `{"titulo":"Central do Brasil","genero":"Drama","ano":1998}` (`pais` e `diretor` opcionais) |
| `GET /filmes/{id}/avaliacoes` | Lista as avaliações de um filme |
| `POST /filmes/{id}/avaliacoes` | Avalia de 1 a 5: `{"usuarioId":1,"nota":5}`; avaliar de novo troca a nota |
| `GET /usuarios` · `GET /generos` | Opções para os cadastros |
| `GET /analytics/...` | Data Mart: `filmes-populares`, `top10-por-genero`, `generos`, `faixas-etarias`, `paises` |
| `GET /actuator/health` | Saúde da aplicação |

## Fluxo de dados

### 1. Data Lake: `datalake/raw`

| Arquivo | Conteúdo | Origem |
|---|---|---|
| `movies.csv` | 86 filmes, 6 gêneros, pelo menos 13 por gênero | Real, da [OMDb API](https://www.omdbapi.com/) |
| `users.csv` | 120 usuários válidos + 3 linhas inválidas | **Fictício**, gerado com semente fixa |
| `ratings.csv` | 2.000 avaliações válidas + 6 linhas inválidas ou repetidas | **Fictício**, gerado com semente fixa |

Como as avaliações são sorteadas, os resultados demonstram a técnica e **não** a opinião real do público.
O ano dos filmes é o informado pela OMDb, que às vezes traz o do lançamento nos Estados Unidos.

### 2. ETL e Data Warehouse: schema `dw`

O [ETL](src/main/java/com/ada/movieflix/etl) lê os CSVs e:

- **limpa**: rejeita nota fora de 1 a 5, data inválida, campo obrigatório vazio e usuário ou filme inexistente;
- **padroniza**: traduz gêneros e países e adota o primeiro gênero da OMDb como principal;
- **protege**: mascara os nomes (`Maria Silva` → `M*** S***`), pensando na LGPD;
- **carrega** com `ON CONFLICT DO NOTHING`: repetir não duplica nem altera notas dadas na aplicação;
- **ajusta as sequências de ID**, para que novos cadastros não colidam com os do CSV;
- **registra** cada arquivo em `dw.cargas_etl`: horário, status, linhas lidas, inseridas, ignoradas e rejeitadas.

Cada arquivo é uma transação: se algo falhar, nada dele entra e a falha fica registrada.
Para repetir a carga: `docker compose run --rm etl`.

Tabelas: `filmes`, `usuarios`, `avaliacoes` e `cargas_etl`. Por simplicidade, a aplicação grava direto no `dw`,
e por isso uma nota nova aparece na hora no Data Mart. Em uma empresa, o banco da aplicação e o DW seriam separados.

### 3. Data Mart: schema `mart`

| View | Responde |
|---|---|
| `top10_filmes_por_genero` | Os 10 melhores de cada gênero, com **no mínimo 10 avaliações** |
| `nota_media_por_faixa_etaria` | Como cada idade avalia |
| `avaliacoes_por_pais` | Quantas avaliações vêm de cada país |
| `desempenho_filmes` | Popularidade e média de cada filme |
| `desempenho_generos` | Média e volume por gênero |

## Consultas analíticas

```
docker compose exec db psql -U movieflix -f /sql/consultas.sql
```

Resultados da carga original ([todas as consultas](sql/consultas.sql)):

**Quais os 5 filmes mais populares?** (mais avaliados)

| Filme | Gênero | Avaliações | Média |
|---|---|---:|---:|
| A Nightmare on Elm Street | Terror | 57 | 2,54 |
| My Neighbor Totoro | Animação | 54 | 3,52 |
| Gladiator | Ação | 49 | 3,08 |
| The Boy and the World | Animação | 48 | 2,69 |
| The Dark Knight | Crime | 46 | 3,54 |

**Qual gênero tem a melhor avaliação média?** (mínimo de 10 avaliações) Crime, com 3,72 (406 avaliações), seguido de Drama, com 3,65.

**Qual país assiste mais filmes?** Brasil, com 593 avaliações, seguido de Estados Unidos (303) e Portugal (264).
Não há dados de exibição, então o número de avaliações é usado como aproximação.

## Demonstração

Capturas reais de 25/12/2026. Os números diferem um pouco dos resultados da carga original acima,
porque o banco já tinha um filme e notas registrados pela aplicação.

**Pipeline verde no GitHub Actions**

![Execução do pipeline ci-cd concluída com sucesso no GitHub Actions](docs/prints/01-actions.png)

**Imagem publicada no Docker Hub**

![Página da imagem fariasmarcos/movieflix no Docker Hub, com as tags latest e do commit](docs/prints/02-dockerhub.png)

**Aplicação acessada pelo Nginx**

![Tela do MovieFlix com os formulários de avaliação e cadastro e a lista de filmes](docs/prints/03-aplicacao.png)

**Resultados do Data Mart**

![Filmes mais populares, médias por gênero e idade, avaliações por país e top 10 por gênero](docs/prints/04-data-mart.png)

**Consultas analíticas no PostgreSQL**

![Saída do psql ao executar sql/consultas.sql](docs/prints/05-consultas.png)

## Roteiro de demonstração

1. Mostre a aba **Actions** com o pipeline verde e a imagem no Docker Hub.
2. Suba tudo com `docker compose up -d --build` e veja o ETL terminar: `docker compose logs etl`.
3. Abra <http://localhost:8080> (a porta é a do Nginx) e observe o total do país de um usuário em **Países que mais avaliam**.
4. Cadastre um filme, avalie-o com esse usuário e veja o total do país aumentar.
5. Execute as consultas SQL acima; a última mostra o histórico de cargas.
6. Repita a carga com `docker compose run --rm etl`: nada é duplicado e a sua nota continua lá.

## CI/CD

O [workflow](.github/workflows/ci-cd.yml) roda a cada push na `main` e em pull requests:

1. **Testes** JUnit com um PostgreSQL de verdade.
2. **Build** da imagem Docker.
3. **ETL** em um banco vazio.
4. **Smoke test**: a aplicação sobe, responde, cadastra um filme, recebe uma nota e entrega a tela.
5. **Data Mart**: confere que todas as views retornam dados.
6. **Push** para o Docker Hub, com as tags `latest` e o código do commit (só na `main`).

Requer os segredos `DOCKERHUB_USER` e `DOCKERHUB_TOKEN` no repositório.

## Desenvolvimento

Testes, sem instalar Java nem Maven:

```
docker compose -f compose.test.yaml run --rm testes
docker compose -f compose.test.yaml down
```

**Gerar os CSVs de novo** (opcional): copie `.env.example` para `.env`, preencha `OMDB_API_KEY` e execute no PowerShell:

```powershell
docker run --rm --env-file .env -v "${PWD}:/projeto" -w /projeto maven:3.9.16-eclipse-temurin-21-noble sh -c "java tools/GerarMovies.java && java tools/GerarUsuariosEAvaliacoes.java"
```

A chave é usada só por essa ferramenta. O `.env` fica fora do Git e da imagem Docker.
As senhas do banco no `compose.yaml` são apenas para uso local: o PostgreSQL não abre porta para fora do Docker.

## Créditos

Dados de filmes: [OMDb API](https://www.omdbapi.com/), licença [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/).
Material de base: [caixa-turma-1751](https://github.com/raonis/caixa-turma-1751).
