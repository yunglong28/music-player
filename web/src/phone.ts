import { Adb, AdbDaemonTransport } from "@yume-chan/adb";
import AdbWebCredentialStore from "@yume-chan/adb-credential-web";
import { AdbDaemonWebUsbDevice, AdbDaemonWebUsbDeviceManager } from "@yume-chan/adb-daemon-webusb";
import { parseFree, parseRemoteFiles, q } from "./plan";

export const INTERNAL_ROOT = "/sdcard/Music/Lettore";
const SD_PATTERN = /^[0-9A-F]{4}-[0-9A-F]{4}$/;

export interface Target {
  id: string;
  label: string;
  root: string;
  free: number;
}

const credentials = new AdbWebCredentialStore("Sincronizza Lettore");

export const supported = AdbDaemonWebUsbDeviceManager.BROWSER !== undefined;

/** Un telefono collegato e autorizzato. */
export class Phone {
  private constructor(
    readonly adb: Adb,
    readonly model: string,
  ) {}

  /**
   * Collega il telefono. Con [pick] mostra la finestra di Chrome per sceglierlo,
   * altrimenti usa uno già autorizzato in passato, se è collegato.
   */
  static async connect(pick: boolean): Promise<Phone | undefined> {
    const manager = AdbDaemonWebUsbDeviceManager.BROWSER;
    if (!manager) throw new Error("Questo browser non può usare l'USB: apri la pagina in Chrome.");
    const device = pick ? await manager.requestDevice() : (await manager.getDevices())[0];
    if (!device) return undefined;
    let connection;
    try {
      connection = await device.connect();
    } catch (error) {
      if (error instanceof AdbDaemonWebUsbDevice.DeviceBusyError) {
        throw new Error("Il telefono è occupato da adb sul Mac. Nel Terminale: ~/Downloads/platform-tools/adb kill-server");
      }
      throw error;
    }
    const transport = await AdbDaemonTransport.authenticate({ serial: device.serial, connection, credentialStore: credentials });
    const adb = new Adb(transport);
    const model = (await adb.subprocess.noneProtocol.spawnWaitText("getprop ro.product.model")).trim();
    return new Phone(adb, model || device.name);
  }

  get disconnected(): Promise<void> {
    return this.adb.disconnected;
  }

  async shell(command: string): Promise<string> {
    return (await this.adb.subprocess.noneProtocol.spawnWaitText(command)).replace(/\r/g, "");
  }

  async free(path: string): Promise<number> {
    return parseFree(await this.shell(`df -k ${q(path)}`));
  }

  /** Memoria interna e, se inserita, la scheda SD. */
  async targets(): Promise<Target[]> {
    const targets: Target[] = [{ id: "internal", label: "Telefono", root: INTERNAL_ROOT, free: await this.free("/sdcard") }];
    for (const name of (await this.shell("ls /storage")).split(/\s+/)) {
      if (SD_PATTERN.test(name)) {
        const base = `/storage/${name}`;
        targets.push({ id: `sd:${name}`, label: "Scheda SD", root: `${base}/Music/Lettore`, free: await this.free(base) });
      }
    }
    return targets;
  }

  /** Percorso relativo → dimensione dei file già nella cartella del Lettore. */
  async files(root: string): Promise<Map<string, number>> {
    const out = await this.shell(`[ -d ${q(root)} ] && find ${q(root)} -type f -exec stat -c '%s|%n' {} +`);
    return parseRemoteFiles(out, root);
  }

  async push(file: File, path: string): Promise<void> {
    const sync = await this.adb.sync();
    try {
      await sync.write({
        filename: path,
        file: file.stream() as never,
        permission: 0o644,
        mtime: Math.floor(file.lastModified / 1000),
      });
    } finally {
      await sync.dispose();
    }
  }

  async writeText(path: string, text: string): Promise<void> {
    await this.push(new File([text], "script.sh"), path);
  }

  async reboot(): Promise<void> {
    await this.adb.power.reboot();
  }

  async close(): Promise<void> {
    await this.adb.close();
  }
}
