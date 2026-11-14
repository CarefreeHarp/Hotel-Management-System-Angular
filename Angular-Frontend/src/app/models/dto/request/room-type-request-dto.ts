export interface RoomTypeRequestDTO {
  name: string;
  description: string;
  nightlyPrice: number;
  maxCapacity: number;
  mainPhoto: string;
  secondaryPhotos: string[];
}
