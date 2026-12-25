# GUERREIRO AI — base Android 0.1.1

Projeto Android nativo em Kotlin + Jetpack Compose, preparado para compilar um APK de teste por GitHub Actions.

## O que já existe nesta base

- Interface inicial em preto e verde neon, com menu lateral.
- Retrato estático do Guerreiro quando está em repouso e GIF neural em loop somente durante o processamento da resposta.
- Tela de chat que envia mensagens para OpenRouter.
- Modo automático usando `openrouter/free`.
- Campo para selecionar manualmente um identificador de modelo.
- Tentativa de fallback para `openrouter/free` quando o modelo manual falhar.
- Configurações para inserir, mostrar/ocultar, salvar, testar e remover a chave OpenRouter.
- A chave é criptografada com AES-GCM; a chave de criptografia fica no Android Keystore do próprio aparelho.
- Terminal ainda não liberado; permanece planejado para um ambiente isolado dentro do app.

## O que ainda NÃO está implementado

Esta é a primeira base funcional, não o GUERREIRO AI completo. Ainda faltam: login Google, banco de dados e sincronização na nuvem entre os dois celulares, memória permanente, resumos automáticos e descarte de mensagens antigas por limite de contexto, upload/análise de imagens e documentos, pesquisa web e ferramentas de agente, terminal Linux isolado e histórico persistente de conversas.

A animação de trabalho usa o GIF recuperado da outra sessão (24 quadros, 10 fps), otimizado para 720 × 898 para reduzir o tamanho do APK sem mudar a sequência. A chave OpenRouter fica guardada apenas no aparelho onde foi digitada nesta versão. Ela não é sincronizada para o segundo celular. A conexão direta do app com OpenRouter também não substitui um backend seguro para um agente com ferramentas: isso será tratado na etapa de nuvem.

## Como a conexão funciona

O app usa `POST https://openrouter.ai/api/v1/chat/completions` com `Authorization: Bearer ...`. O modo automático usa `openrouter/free`. O botão **Testar conexão** faz uma chamada real à API e, portanto, consome uma solicitação do limite gratuito da conta.

Documentação oficial: https://openrouter.ai/docs

## Gerar o APK sem instalar ferramentas no celular

O projeto inclui o workflow `.github/workflows/build-apk.yml`.

1. Crie um repositório privado no GitHub.
2. Envie os arquivos deste projeto para o repositório (não envie nenhuma chave OpenRouter).
3. Abra a aba **Actions** do repositório.
4. Selecione **Build GUERREIRO AI APK** e toque em **Run workflow**.
5. Quando terminar, abra a execução e baixe o artefato `guerreiro-ai-debug-apk`.
6. Extraia `app-debug.apk` e instale no Android, permitindo a instalação pelo navegador/gerenciador de arquivos quando o sistema pedir.

O GitHub Actions usa a cota de execução da sua conta. O workflow só compila; não publica o app na Play Store.

## Requisitos de compilação

- JDK 17
- Gradle 8.13
- Kotlin 2.3.0
- Android Gradle Plugin 8.13.0
- Android SDK Platform 36

## Segurança importante

A chave é criptografada localmente pelo Android Keystore e não é gravada no código-fonte. Nesta versão, porém, o próprio app faz chamadas diretas à OpenRouter. Em aparelho comprometido ou com depuração avançada, nenhuma chave guardada em cliente pode ser considerada absolutamente secreta. Para sincronizar a chave entre aparelhos sem entregá-la ao servidor em texto puro, será necessário implementar o fluxo de criptografia ponta a ponta e recuperação.
