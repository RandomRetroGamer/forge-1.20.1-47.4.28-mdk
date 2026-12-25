Mad God - Minecraft Java Edition 26.4 (Forge)
=============================================

Install on the client and the server
------------------------------------
Use Java 25, Minecraft 26.4 and Forge 67.0.8. Install these two mods in
the mods folder of each Forge instance:

  - madgod-Alpha-26.4.jar
  - Simple Voice Chat 2.6.28+26.4 (Forge, not NeoForge or Fabric)

Forge: https://files.minecraftforge.net/net/minecraftforge/forge/index_26.4.html
Voice Chat: https://modrinth.com/mod/simple-voice-chat/version/3aljjZiF

Do not load the 1.20.1 mod jar alongside this port. Start with a new world
or a disposable copy. This branch uses the new saved-data layout and has
not been tested for importing existing mod data from 1.20.1.

Quick check
-----------
As an operator, run /hunter add <player>. The hunter can open the menu
with Z or /hunter menu, and use F to grab or throw. Both keys can be
rebound in Controls. Use /hunter remove <player> to remove the role.
For a multiplayer check, compare the chosen viewer with another player:
verify visibility and voice routing, then test possession and /hunter release.
Only test destructive world abilities in a disposable world.

Build and verify
----------------
Use the Gradle wrapper with a JDK (25 recommended). The project targets Java
25 and configures Gradle toolchain provisioning. Run from the project root:

  .\gradlew.bat clean build
  .\gradlew.bat -PgameTests runGameTestServer
  .\gradlew.bat -PgameTests runClient

On Linux/macOS use ./gradlew instead of .\gradlew.bat. The first build needs
network access. The distributable is build/libs/madgod-Alpha-26.4.jar.

The build tests plugin registration against the matching Voice Chat API.
The GameTest checks anger and trail persistence, entities, hunter flight,
visibility and menu packet sending through an embedded player connection.
The client smoke test checks model baking, entity renderers and limb
visibility, then exits. Omit -PgameTests for an interactive development run.

Forge 67.0.8 rejects an @OnlyIn annotation in Simple Voice Chat 2.6.28
in its development loader. Development runs therefore omit Voice Chat.
The packaged mod requires it on both sides and does not bundle it.
Live voice routing requires a regular Forge installation with both mods.
