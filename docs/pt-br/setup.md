---
title: Configuração e permissões
description: "Instale o CAPod, conceda as permissões de Bluetooth, configure um perfil de dispositivo e escolha quanto ele roda em segundo plano."
permalink: /pt-br/setup
lang: pt-BR
translation_key: setup
source_hash: 05078be09210db30
---
# Configuração e permissões
{: #setup--permissions }

Primeiro, pareie seus AirPods com o telefone nas configurações de Bluetooth do Android. O CAPod não pareia dispositivos, ele usa o pareamento que o Android já tem.

Instale o CAPod pelo [Google Play, GitHub ou F-Droid](/pt-br/#download), abra-o e toque em **Continuar**. O painel então mostra um cartão para cada permissão que o CAPod ainda precisa.

## Permissões
{: #permissions }

Toque em **Conceder permissão** em cada cartão. As permissões que aparecem dependem da sua versão do Android e dos recursos que você ativar.

| Permissão | Versão do Android | Por quê |
|---|---|---|
| **Varredura Bluetooth** e **Conexão Bluetooth** (o Android as chama de *Dispositivos por perto*) | 12 ou mais recente | Receber as transmissões dos seus AirPods e se comunicar com AirPods conectados. |
| **Mostrar notificações** | 13 ou mais recente | Notificação de bateria e lembretes. |
| **Bluetooth** e **Acesso à localização precisa** | 11 ou mais antigo | O Android só entrega resultados da varredura Bluetooth a apps com acesso à localização. O CAPod não usa a sua localização. |
| **Acesso à localização em segundo plano** | 10 e 11 | Só quando a **Conexão automática** está ativada, para que a varredura continue em segundo plano. |
| **Desativar otimizações de bateria** | todas | Só quando a **Conexão automática** está ativada, para que o Android não interrompa o CAPod. |
| **Janela de Alerta do Sistema** (*Sobrepor a outros apps*) | todas | Só para pop-ups, ou quando um toque está configurado para abrir o assistente de voz. |

No Android 12 ou mais recente, o CAPod informa ao Android que nunca deduz a sua localização a partir das varreduras Bluetooth, então não precisa de nenhuma permissão de localização.

## Configure o perfil do dispositivo
{: #profile }

Um perfil diz ao CAPod quais são os seus fones. Na primeira inicialização, o CAPod cria um perfil vazio chamado **Meus Fones de Ouvido**. Abra **Configurações** e depois **Dispositivos**, ou toque em **Gerenciar dispositivos** no painel, e edite-o:

1. **Nome do perfil**: qualquer nome que você quiser.
2. **Modelo do dispositivo**: o seu modelo exato. O CAPod só reconhece transmissões que correspondem a ele. Veja [Compatibilidade](/pt-br/compatibility#models).
3. **Dispositivo pareado**: escolha seus AirPods na lista de dispositivos pareados com este telefone. Sem isso, o CAPod só mostra a bateria enquanto o app está aberto. Veja [Monitoramento em segundo plano](#background).
4. **Chave de Identidade** e **Chave de Criptografia**: opcionais. Elas dão porcentagens exatas de bateria e garantem que o CAPod nunca mostre os AirPods de outra pessoa. Em muitos telefones, o CAPod as preenche sozinho. Veja [Chaves dos AirPods](/pt-br/airpod-keys).
5. **Qualidade Mínima do Sinal**: ignora dispositivos com sinal mais fraco que esse. Aumente se o CAPod detectar os AirPods de outras pessoas. Diminua se os seus só forem vistos quando estão bem ao lado do telefone.
6. Toque em **Salvar perfil**. Seus fones então aparecem no painel quando estão por perto.

Você pode adicionar um perfil para cada par de fones. Arraste os perfis na lista para mudar a ordem; os perfis mais acima têm prioridade. A versão gratuita mostra um perfil no painel, mais perfis requerem o Pro.

## Monitoramento em segundo plano
{: #background }

O CAPod não tem um botão para ligar o monitoramento. Ele decide quanto rodar com base no seu primeiro perfil que tem um dispositivo pareado:

- **Nenhum dispositivo pareado**: o CAPod só atualiza enquanto o app está aberto. O painel mostra **Monitoramento em segundo plano está desativado**. Pop-ups, reprodução e pausa automáticas e notificações não funcionam.
- **Dispositivo pareado definido**: o CAPod roda em segundo plano enquanto esses AirPods estão conectados e para pouco depois que eles se desconectam.
- **Conexão automática ativada** nas configurações do dispositivo desse perfil: o CAPod roda o tempo todo, para poder pedir ao Android que conecte os AirPods quando eles estão por perto.

Enquanto o CAPod roda em segundo plano, o Android exige uma notificação. Ela se chama **Status do dispositivo** e mostra os níveis de bateria. Para continuar monitorando sem vê-la, abra **Configurações**, depois a entrada **Configurações** dos ajustes gerais, e ative **Notificação extra** em **Outros**. O CAPod então mostra uma segunda notificação só enquanto um dispositivo está conectado, e você pode silenciar o canal **Status do dispositivo** nas configurações de notificação do Android.

Alguns fabricantes encerram apps em segundo plano mesmo quando eles mostram uma notificação. Se o CAPod parar de atualizar depois de um tempo, permita que ele rode em segundo plano e exclua-o da otimização de bateria. O site [dontkillmyapp.com](https://dontkillmyapp.com) tem instruções para a maioria dos telefones.

## Configurações do dispositivo
{: #device-settings }

Toque no botão de configurações no cartão de um dispositivo no painel para abrir as **Configurações do dispositivo**. O que aparece ali depende da conexão:

- **Reações** (reprodução e pausa automáticas, pop-ups, conexão automática, notificações) precisam de um dispositivo pareado no perfil que esteja conectado ao telefone.
- **Controle de ruído**, **Som** e **Controles** também precisam de uma conexão direta com os AirPods. Se o Bluetooth do telefone não oferecer suporte a isso, o CAPod mostra **Configurações avançadas indisponíveis**. Veja [Compatibilidade](/pt-br/compatibility#airpods-settings).
- **Dispositivo não está próximo** significa que o CAPod não está recebendo nada do dispositivo no momento.
