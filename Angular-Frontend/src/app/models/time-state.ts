export interface TimeState {
  currentDateTime: string;
  targetDateTime?: string;
  advancing: boolean;
  progress: number;
  error?: string;
}
