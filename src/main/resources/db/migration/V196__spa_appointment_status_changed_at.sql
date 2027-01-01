-- When an appointment was marked completed, cancelled or a no-show: a completed or no-show one can be put back to
-- booked by a manager on the day it was marked. Empty for appointments marked before this column existed.
ALTER TABLE "SpaAppointment" ADD COLUMN "statusChangedAt" timestamp(3);
