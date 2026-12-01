-- MySQL Workbench Forward Engineering

SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0;
SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0;
SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';

-- -----------------------------------------------------
-- Schema mydb
-- -----------------------------------------------------
-- -----------------------------------------------------
-- Schema G07_roadhaz
-- -----------------------------------------------------

-- -----------------------------------------------------
-- Schema G07_roadhaz
-- -----------------------------------------------------
CREATE SCHEMA IF NOT EXISTS `G07_roadhaz` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci ;
USE `G07_roadhaz` ;

-- -----------------------------------------------------
-- Table `G07_roadhaz`.`barangay`
-- -----------------------------------------------------
CREATE TABLE IF NOT EXISTS `G07_roadhaz`.`barangay` (
  `brgycode` VARCHAR(8) NOT NULL,
  `brgyname` VARCHAR(45) NOT NULL,
  PRIMARY KEY (`brgycode`))
ENGINE = InnoDB;


-- -----------------------------------------------------
-- Table `G07_roadhaz`.`road`
-- -----------------------------------------------------
CREATE TABLE IF NOT EXISTS `G07_roadhaz`.`road` (
  `roadno` VARCHAR(12) NOT NULL,
  `roadname` VARCHAR(120) NOT NULL,
  `brgycode` VARCHAR(8) NOT NULL,
  `landmark` VARCHAR(180) NOT NULL,
  `assetype` ENUM('Roadway', 'Bridge') NOT NULL,
  `revno` INT UNSIGNED NOT NULL DEFAULT '1',
  PRIMARY KEY (`roadno`),
  INDEX `brgycode_idx` (`brgycode` ASC) VISIBLE,
  CONSTRAINT `brgycode`
    FOREIGN KEY (`brgycode`)
    REFERENCES `G07_roadhaz`.`barangay` (`brgycode`)
    ON DELETE NO ACTION
    ON UPDATE NO ACTION)
ENGINE = InnoDB
DEFAULT CHARACTER SET = utf8mb4
COLLATE = utf8mb4_0900_ai_ci;


-- -----------------------------------------------------
-- Table `G07_roadhaz`.`bridge`
-- -----------------------------------------------------
CREATE TABLE IF NOT EXISTS `G07_roadhaz`.`bridge` (
  `bridgeno` VARCHAR(12) NOT NULL,
  `spanm` DECIMAL(8,2) UNSIGNED NOT NULL,
  `bridgemt` ENUM('Concrete', 'Steel', 'Composite') NOT NULL,
  PRIMARY KEY (`bridgeno`),
  CONSTRAINT `roadno`
    FOREIGN KEY (`bridgeno`)
    REFERENCES `G07_roadhaz`.`road` (`roadno`)
    ON DELETE NO ACTION
    ON UPDATE NO ACTION)
ENGINE = InnoDB;


-- -----------------------------------------------------
-- Table `G07_roadhaz`.`bridgecheck`
-- -----------------------------------------------------
CREATE TABLE IF NOT EXISTS `G07_roadhaz`.`bridgecheck` (
  `checkno` VARCHAR(16) NOT NULL,
  `bridgeno` VARCHAR(12) NOT NULL,
  `checkdt` DATE NOT NULL,
  `checkby` VARCHAR(100) NOT NULL,
  `jointcon` ENUM('NoConcern', 'Concern', 'Unknown') NOT NULL,
  `bearcon` ENUM('NoConcern', 'Concern', 'Unknown') NOT NULL,
  `notes` VARCHAR(255) NOT NULL,
  `revno` INT UNSIGNED NOT NULL DEFAULT '1',
  PRIMARY KEY (`checkno`),
  INDEX `bridgecheck_ibfk_1_idx` (`bridgeno` ASC) VISIBLE,
  CONSTRAINT `bridgecheck_ibfk_1`
    FOREIGN KEY (`bridgeno`)
    REFERENCES `G07_roadhaz`.`bridge` (`bridgeno`)
    ON DELETE RESTRICT
    ON UPDATE RESTRICT)
ENGINE = InnoDB
DEFAULT CHARACTER SET = utf8mb4
COLLATE = utf8mb4_0900_ai_ci;


-- -----------------------------------------------------
-- Table `G07_roadhaz`.`contractor`
-- -----------------------------------------------------
CREATE TABLE IF NOT EXISTS `G07_roadhaz`.`contractor` (
  `contno` VARCHAR(12) NOT NULL,
  `contname` VARCHAR(120) NOT NULL,
  `contact` VARCHAR(100) NOT NULL,
  `mobile` VARCHAR(24) NULL DEFAULT NULL,
  `email` VARCHAR(120) NULL DEFAULT NULL,
  `address` VARCHAR(180) NOT NULL,
  `regdate` DATE NOT NULL,
  `active` TINYINT UNSIGNED NOT NULL DEFAULT '1',
  `revno` INT UNSIGNED NOT NULL DEFAULT '1',
  PRIMARY KEY (`contno`))
ENGINE = InnoDB
DEFAULT CHARACTER SET = utf8mb4
COLLATE = utf8mb4_0900_ai_ci;


-- -----------------------------------------------------
-- Table `G07_roadhaz`.`hazard`
-- -----------------------------------------------------
CREATE TABLE IF NOT EXISTS `G07_roadhaz`.`hazard` (
  `hazardno` VARCHAR(16) NOT NULL,
  `roadno` VARCHAR(12) NOT NULL,
  `reportdt` DATE NOT NULL,
  `reporter` VARCHAR(100) NOT NULL,
  `haztype` ENUM('Surface', 'Obstruction', 'Drainage', 'Structural', 'Other') NOT NULL,
  `details` VARCHAR(255) NOT NULL,
  `status` ENUM('Reported', 'Confirmed', 'Resolved', 'Dismissed') NOT NULL DEFAULT 'Reported',
  `closedt` DATE NULL DEFAULT NULL,
  `revno` INT UNSIGNED NOT NULL DEFAULT '1',
  PRIMARY KEY (`hazardno`),
  INDEX `ix_asset_report` (`roadno` ASC, `reportdt` ASC) VISIBLE,
  CONSTRAINT `hazard_ibfk_1`
    FOREIGN KEY (`roadno`)
    REFERENCES `G07_roadhaz`.`road` (`roadno`)
    ON DELETE RESTRICT
    ON UPDATE RESTRICT)
ENGINE = InnoDB
DEFAULT CHARACTER SET = utf8mb4
COLLATE = utf8mb4_0900_ai_ci;


-- -----------------------------------------------------
-- Table `G07_roadhaz`.`workorder`
-- -----------------------------------------------------
CREATE TABLE IF NOT EXISTS `G07_roadhaz`.`workorder` (
  `workno` VARCHAR(16) NOT NULL,
  `hazardno` VARCHAR(16) NOT NULL,
  `contno` VARCHAR(12) NOT NULL,
  `issuedt` DATE NOT NULL,
  `targetdt` DATE NOT NULL,
  `scope` VARCHAR(255) NOT NULL,
  `status` ENUM('Assigned', 'InProgress', 'Completed', 'Cancelled') NOT NULL DEFAULT 'Assigned',
  `finishdt` DATE NULL DEFAULT NULL,
  `verifyby` VARCHAR(100) NULL DEFAULT NULL,
  `remarks` VARCHAR(255) NULL DEFAULT NULL,
  `revno` INT UNSIGNED NOT NULL DEFAULT '1',
  PRIMARY KEY (`workno`),
  INDEX `ix_contractor_issue` (`contno` ASC, `issuedt` ASC) VISIBLE,
  INDEX `ix_hazard_state` (`hazardno` ASC, `status` ASC) VISIBLE,
  CONSTRAINT `workorder_ibfk_1`
    FOREIGN KEY (`hazardno`)
    REFERENCES `G07_roadhaz`.`hazard` (`hazardno`)
    ON DELETE RESTRICT
    ON UPDATE RESTRICT,
  CONSTRAINT `workorder_ibfk_2`
    FOREIGN KEY (`contno`)
    REFERENCES `G07_roadhaz`.`contractor` (`contno`)
    ON DELETE RESTRICT
    ON UPDATE RESTRICT)
ENGINE = InnoDB
DEFAULT CHARACTER SET = utf8mb4
COLLATE = utf8mb4_0900_ai_ci;


-- -----------------------------------------------------
-- Table `G07_roadhaz`.`worklog`
-- -----------------------------------------------------
CREATE TABLE IF NOT EXISTS `G07_roadhaz`.`worklog` (
  `workno` VARCHAR(16) NOT NULL,
  `logseq` SMALLINT UNSIGNED NOT NULL,
  `logdate` DATE NOT NULL,
  `activity` ENUM('Preparation', 'Repair', 'Clearing', 'Inspection', 'Other') NOT NULL,
  `workers` SMALLINT UNSIGNED NOT NULL,
  `hours` DECIMAL(8,2) NOT NULL,
  `notes` VARCHAR(255) NOT NULL,
  `revno` INT UNSIGNED NOT NULL DEFAULT '1',
  PRIMARY KEY (`workno`, `logseq`),
  INDEX `ix_log_date` (`logdate` ASC) VISIBLE,
  CONSTRAINT `worklog_ibfk_1`
    FOREIGN KEY (`workno`)
    REFERENCES `G07_roadhaz`.`workorder` (`workno`)
    ON DELETE RESTRICT
    ON UPDATE RESTRICT)
ENGINE = InnoDB
DEFAULT CHARACTER SET = utf8mb4
COLLATE = utf8mb4_0900_ai_ci;


-- -----------------------------------------------------
-- Table `G07_roadhaz`.`roadway`
-- -----------------------------------------------------
CREATE TABLE IF NOT EXISTS `G07_roadhaz`.`roadway` (
  `roadwayno` VARCHAR(12) NOT NULL,
  `surface` ENUM('Concrete', 'Asphalt', 'Gravel') NOT NULL,
  `lanes` SMALLINT UNSIGNED NOT NULL,
  PRIMARY KEY (`roadwayno`),
  CONSTRAINT `roadway_ibfk_1`
    FOREIGN KEY (`roadwayno`)
    REFERENCES `G07_roadhaz`.`road` (`roadno`)
    ON DELETE NO ACTION
    ON UPDATE NO ACTION)
ENGINE = InnoDB;


-- -----------------------------------------------------
-- Table `G07_roadhaz`.`assessment`
-- -----------------------------------------------------
CREATE TABLE IF NOT EXISTS `G07_roadhaz`.`assessment` (
  `assessmentno` VARCHAR(16) NOT NULL,
  `hazardno` VARCHAR(16) NOT NULL,
  `severity` ENUM('Unassessed', 'Low', 'Moderate', 'High') NOT NULL DEFAULT 'Unassessed',
  `inspdate` DATE NOT NULL,
  `inspby` VARCHAR(100) NOT NULL,
  `findings` VARCHAR(255) NOT NULL,
  PRIMARY KEY (`assessmentno`, `hazardno`),
  INDEX `hazardno_idx` (`hazardno` ASC) VISIBLE,
  CONSTRAINT `hazardno`
    FOREIGN KEY (`hazardno`)
    REFERENCES `G07_roadhaz`.`hazard` (`hazardno`)
    ON DELETE NO ACTION
    ON UPDATE NO ACTION)
ENGINE = InnoDB;

USE `G07_roadhaz`;

DELIMITER $$
USE `G07_roadhaz`$$
CREATE DEFINER = CURRENT_USER TRIGGER `G07_roadhaz`.`road_inc_revno` BEFORE UPDATE ON `road` FOR EACH ROW
BEGIN
	SET NEW.revno = OLD.revno + 1;

END$$

USE `G07_roadhaz`$$
CREATE DEFINER = CURRENT_USER TRIGGER `G07_roadhaz`.`bridgecheck_BEFORE_UPDATE` BEFORE UPDATE ON `bridgecheck` FOR EACH ROW
BEGIN
	SET NEW.revno = OLD.revno + 1;
END$$

USE `G07_roadhaz`$$
CREATE DEFINER = CURRENT_USER TRIGGER `G07_roadhaz`.`contractor_inc_revno` BEFORE UPDATE ON `contractor` FOR EACH ROW
BEGIN
	SET NEW.revno = OLD.revno + 1;

END$$

USE `G07_roadhaz`$$
CREATE DEFINER = CURRENT_USER TRIGGER `G07_roadhaz`.`hazard_BEFORE_UPDATE` BEFORE UPDATE ON `hazard` FOR EACH ROW
BEGIN
	SET NEW.revno = OLD.revno + 1;
END$$

USE `G07_roadhaz`$$
CREATE DEFINER = CURRENT_USER TRIGGER `G07_roadhaz`.`workorder_BEFORE_UPDATE` BEFORE UPDATE ON `workorder` FOR EACH ROW
BEGIN
	SET NEW.revno = OLD.revno + 1;
END$$

USE `G07_roadhaz`$$
CREATE DEFINER = CURRENT_USER TRIGGER `G07_roadhaz`.`worklog_BEFORE_UPDATE` BEFORE UPDATE ON `worklog` FOR EACH ROW
BEGIN
	SET NEW.revno = OLD.revno + 1;
END$$


DELIMITER ;

SET SQL_MODE=@OLD_SQL_MODE;
SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS;
SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS;
