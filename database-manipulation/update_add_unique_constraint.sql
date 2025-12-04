-- Update existing report_offenses table to add unique constraint
-- This prevents duplicate offense records for the same report

-- First, remove any existing duplicates (if any)
-- Keep only the first occurrence of each duplicate
DELETE t1 FROM report_offenses t1
INNER JOIN report_offenses t2 
WHERE t1.offense_id > t2.offense_id 
  AND t1.report_number = t2.report_number 
  AND t1.offense_code = t2.offense_code 
  AND t1.offense_date = t2.offense_date;

-- Add the unique constraint
ALTER TABLE report_offenses 
ADD UNIQUE KEY unique_report_offense (report_number, offense_code, offense_date);

-- Verify the constraint was added
SHOW CREATE TABLE report_offenses;


