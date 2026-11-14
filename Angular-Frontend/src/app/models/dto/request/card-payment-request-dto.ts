// Los datos se envían únicamente en el cuerpo del pago y no aparecen en las respuestas.
export interface CardPaymentRequestDTO {
  amount: number;
  cardholderName: string;
  cardNumber: string;
  expiryDate: string;
  securityCode: string;
}
