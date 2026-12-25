# GUERREIRO AI — Android

App Android nativo em Kotlin + Jetpack Compose. Chat com OpenRouter e
compilação automática do APK por GitHub Actions a cada envio para `main`.

## O que já existe

- Visual azul escuro: tela inicial com retrato do Guerreiro, título
  "O que você quer que eu faça?" e cartões de sugestões.
- Navegação inferior: Início, Tarefas, Projetos e Perfil
  (Tarefas e Projetos ainda são telas provisórias).
- Sessões e histórico salvos neste aparelho, criptografados com o cofre
  do Android (Android Keystore), com busca e exclusão com confirmação.
- GIF animado do Guerreiro enquanto a resposta é gerada.
- Chat com OpenRouter: modo automático (`openrouter/free`) ou modelo manual,
  com tentativa de fallback para o roteador gratuito.
- Configurações para inserir, mostrar/ocultar, salvar, testar e remover a
  chave OpenRouter. A chave é criptografada (AES-GCM) e nunca sai do aparelho.
- Testes unitários rodando no GitHub Actions antes de compilar.

## O que ainda NÃO está implementado

- Agente com etapas de tarefa, progresso e geração de relatórios (PDF).
- Anexos, microfone, pesquisa web e outras ferramentas.
- Login Google, sincronização na nuvem e memória entre aparelhos.
- Terminal isolado (planejado, escondido nas Configurações).

## Como a conexão funciona

O app usa `POST https://openrouter.ai/api/v1/chat/completions` com a chave
do usuário. O botão **Testar conexão** faz uma chamada real à API e consome
uma solicitação do limite da conta. Documentação: https://openrouter.ai/docs

## Gerar o APK

Envie código para a branch `main`: o workflow `.github/workflows/build-apk.yml`
roda os testes, compila e publica o artefato `guerreiro-ai-debug-apk`
na página da execução, em Actions.
