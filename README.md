# canvas-lms-downloader

[![CI](https://github.com/joaom-abreu/canvas-lms-downloader/actions/workflows/ci.yml/badge.svg)](https://github.com/joaom-abreu/canvas-lms-downloader/actions/workflows/ci.yml)

CLI em Java que baixa os arquivos de uma matéria do Canvas LMS pela API REST, organizados por módulo.

## Requisitos

- Java 25
- Maven 3.9 ou mais novo

## Configuração

Gere um token no Canvas em **Conta > Configurações > Novo token de acesso**. Depois:

```bash
cp .env.example .env
```

Preencha o `.env` com a URL do seu Canvas e o token, e carregue as variáveis:

```bash
source .env
```

O `.env` está no `.gitignore`. Nunca commite nem compartilhe o token: ele dá acesso à sua conta.

## Uso

```bash
mvn -q compile exec:java
```

Os arquivos vão para `~/canvas`. Para usar outra pasta:

```bash
mvn -q compile exec:java -Dexec.args="$HOME/Documentos/canvas"
```

Se o caminho tiver espaços, use aspas simples por dentro: `-Dexec.args="'$HOME/Meus Arquivos'"`.

O programa lista suas matérias, você digita o número de uma e ele salva os arquivos assim:

```
~/canvas/Banco de Dados/1 - Introdução/slides.pdf
```

No fim, mostra quantos arquivos foram baixados, pulados e quantos falharam. Páginas, tarefas e links externos não são baixados, mas aparecem numa lista com o endereço de cada um.

Ao rodar de novo, arquivos com o mesmo tamanho e a mesma data do Canvas são pulados.

## Estrutura

- `Main`: lê a configuração, mostra o menu e imprime o resumo.
- `CanvasClient`: faz as requisições à API, com paginação, autenticação e novas tentativas.
- `CourseDownloader`: percorre os módulos e salva os arquivos.
- Records (`Course`, `CourseModule`, `ModuleItem`, `CanvasFile`, `DownloadSummary`): os dados.

## Testes

```bash
mvn test
```

Os testes usam um servidor HTTP local e não acessam o Canvas real.

## Licença

[MIT](LICENSE)
