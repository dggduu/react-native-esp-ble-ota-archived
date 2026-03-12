import { TurboModuleRegistry, type TurboModule } from 'react-native';

export interface Spec extends TurboModule {
  scanDevices(): Promise<Object[]>;
  connect(address: string): Promise<boolean>;
  startOta(
    address: string,
    firmwarePath: string,
    useForeground: boolean,
    enableCrc: boolean
  ): Promise<boolean>;
  disconnect(): void;
  addListener(eventName: string): void;
  removeListeners(count: number): void;
}

export default TurboModuleRegistry.get<Spec>('EspBleOta');
