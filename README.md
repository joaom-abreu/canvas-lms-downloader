# canvas-lms-downloader

[![CI](https://github.com/joaom-abreu/canvas-lms-downloader/actions/workflows/ci.yml/badge.svg)](https://github.com/joaom-abreu/canvas-lms-downloader/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-25-ED8B00?logo=openjdk&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-3.9+-C71A36?logo=apachemaven&logoColor=white)
[![Licença](https://img.shields.io/github/license/joaom-abreu/canvas-lms-downloader)](LICENSE)

CLI em Java que baixa os arquivos de uma matéria do Canvas LMS pela API REST, organizados por módulo.

## Requisitos

- Java 25
- Maven 3.9 ou mais novo

## Configuração

```bash
git clone https://github.com/joaom-abreu/canvas-lms-downloader.git
cd canvas-lms-downloader
```

Gere um token no Canvas em **Conta > Configurações > Novo token de acesso**. Depois:

```bash
cp .env.example .env
```

Preencha o `.env` com a URL do seu Canvas e o token, e carregue as variáveis:

```bash
source .env
```

O `.env` está no `.gitignore`. Nunca commite nem compartilhe o token: ele dá acesso à sua conta.

Tokens de aluno expiram em até 30 dias. Quando o programa avisar que o token é inválido ou expirou, gere outro.

## Uso

```bash
mvn -q compile exec:java
```

Os arquivos vão para `~/canvas`. Para usar outra pasta:

```bash
mvn -q compile exec:java -Dexec.args="$HOME/Documentos/canvas"
```

Se o caminho tiver espaços, use aspas simples por dentro: `-Dexec.args="'$HOME/Meus Arquivos'"`.

O programa lista suas matérias e você digita o número de uma:

```
1. Algoritmos
2. Banco de Dados
3. Engenharia de Software
Número da matéria: 2
1 - Introdução
  baixado: slides.pdf
  baixado: plano-de-ensino.pdf
2 - SQL
  baixado: lista-1.pdf

Baixados: 3
Pulados: 0
Falhas: 0
Itens não baixados:
  [Page] Material de apoio - https://canvas.exemplo.com/courses/2/modules/items/9
```

Cada módulo vira uma pasta, como `~/canvas/Banco de Dados/1 - Introdução/slides.pdf`. Páginas, tarefas e links externos não são baixados, mas aparecem na lista do fim.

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
