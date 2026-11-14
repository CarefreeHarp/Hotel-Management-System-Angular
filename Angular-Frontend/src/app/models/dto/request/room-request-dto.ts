import { ActivationStatus } from '../../enums/activation-status';
import { RoomStatus } from '../../enums/room-status';

export interface RoomRequestDTO {
  number: number;
  floor: number;
  status: RoomStatus;
  roomType: { roomTypeId: number };
  activationStatus: ActivationStatus;
}
