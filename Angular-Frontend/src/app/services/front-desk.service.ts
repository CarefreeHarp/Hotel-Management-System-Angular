import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { FrontDeskBoardDTO } from '../models/dto/response/front-desk-response-dto';

@Injectable({ providedIn: 'root' })
export class FrontDeskService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/front-desk';

  // El backend usa su propia fecha para decidir qué es "hoy".
  getBoard(): Observable<FrontDeskBoardDTO> {
    return this
      .http
      .get<FrontDeskBoardDTO>(this.apiUrl);
  }
}
