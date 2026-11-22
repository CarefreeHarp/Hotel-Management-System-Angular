import { ActivationStatus } from '../../enums/activation-status';
import { RoomStatus } from '../../enums/room-status';

export interface RoomRequestDTO {
  status: RoomStatus;
  activationStatus: ActivationStatus;
}
