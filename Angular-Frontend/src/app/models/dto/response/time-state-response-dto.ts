export interface TimeStateDTO {
  currentDateTime: string;
  targetDateTime?: string;
  advancing: boolean;
  progress: number;
  error?: string;
}
