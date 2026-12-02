import { defineConfig } from "vite";

// Percorsi relativi: la pagina funziona sotto https://<utente>.github.io/<repository>/.
export default defineConfig({ base: "./", build: { target: "es2022" } });
