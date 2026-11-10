import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { WorkerDTO } from '../models/dto/worker-dto';
import { FrontDeskRoom } from '../models/front-desk';

// Cuerpo de POST y PUT. La contraseña solo se envía al crear.
export type WorkerData = Omit<WorkerDTO, 'workerId'> & { password?: string };

@Injectable({
  providedIn: 'root',
})
export class WorkerService {
  private readonly http = inject(HttpClient);
  // Recurso REST de WorkerController en Spring Boot.
  private readonly apiUrl = 'http://localhost:8080/workers';

  getAll(): Observable<WorkerDTO[]> {
    return this.http.get<WorkerDTO[]>(this.apiUrl);
  }

  getById(id: number): Observable<WorkerDTO> {
    return this.http.get<WorkerDTO>(`${this.apiUrl}/${id}`);
  }

  add(worker: WorkerData & { password: string }): Observable<void> {
    return this.http.post<void>(this.apiUrl, worker);
  }

  // El backend conserva la contraseña guardada: solo se usa al crear.
  update(id: number, worker: Omit<WorkerData, 'password'>): Observable<void> {
    return this.http.put<void>(`${this.apiUrl}/${id}`, worker);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }

  // El backend decide qué habitaciones ve cada trabajador según su tipo:
  // limpieza para JANITOR y mantenimiento para LABORER.
  getRooms(id: number): Observable<FrontDeskRoom[]> {
    return this.http.get<FrontDeskRoom[]>(`${this.apiUrl}/${id}/rooms`);
  }

  // GET /workers/login?email=...&password=...: igual que el login de los operadores.
  login(email: string, password: string): Observable<WorkerDTO> {
    return this.http.get<WorkerDTO>(`${this.apiUrl}/login`, { params: { email, password } });
  }
}
