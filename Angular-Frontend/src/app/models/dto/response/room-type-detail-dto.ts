// Detalle y formulario de un tipo: todos sus atributos, como RoomTypeDetailDTO en el backend.
export interface RoomTypeDetailDTO {
  roomTypeId: number;
  name: string;
  description: string;
  nightlyPrice: number;
  maxCapacity: number;
  areaSquareMeters: number;
  singleBeds: number;
  doubleBeds: number;
  bathrooms: number;
  tvInches?: number;
  mainPhoto: string;
  secondaryPhotos: string[];
}
