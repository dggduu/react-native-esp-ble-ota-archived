import { NativeModules, NativeEventEmitter, Platform } from 'react-native';
import type { Spec } from './NativeEspBleOta';
import EspBleOtaModule from './NativeEspBleOta';
import type { Device, ProgressData } from './types';

const EspBleOta = (EspBleOtaModule || NativeModules.EspBleOta) as Spec;

if (!EspBleOta) {
  console.error('EspBleOta: Native module not found. Check autolinking and ProGuard.');
}

const emitter = new NativeEventEmitter(EspBleOta as any);

export async function scanDevices(): Promise<Device[]> {
  return (await EspBleOta.scanDevices()) as Device[];
}

export async function connect(address: string): Promise<boolean> {
  return await EspBleOta.connect(address);
}

export async function startOta(
  address: string,
  firmware: string,
  useForeground = true,
  enableCrc = false
): Promise<boolean> {
  const normalizedPath = Platform.OS === 'android' ? firmware.replace('file://', '') : firmware;
  return await EspBleOta.startOta(address, normalizedPath, useForeground, enableCrc);
}

export function disconnect(): void {
  EspBleOta.disconnect();
}

export function onProgress(cb: (data: ProgressData) => void) {
  return emitter.addListener('BleOtaProgress', (e: any) => {
    cb({
      progress: e.progress,
      speed: e.speed ?? 0,
    });
  });
}

export default {
  scanDevices,
  connect,
  startOta,
  disconnect,
  onProgress,
};
