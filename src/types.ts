export interface Device {
  name: string;
  address: string;
  rssi: number;
  manufacturer: string;
  uuids: string[];
}

export interface ProgressData {
  progress: number;
  speed: number;
}
