###################################################################################
# MIT License
#
# Copyright (c) PhotonVision
#
# Permission is hereby granted, free of charge, to any person obtaining a copy
# of this software and associated documentation files (the "Software"), to deal
# in the Software without restriction, including without limitation the rights
# to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
# copies of the Software, and to permit persons to whom the Software is
# furnished to do so, subject to the following conditions:
#
# The above copyright notice and this permission notice shall be included in all
# copies or substantial portions of the Software.
#
# THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
# IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
# FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
# AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
# LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
# OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
# SOFTWARE.
###################################################################################


import math

import swervemodule
import telemetry
import wpilib
import wpilib.simulation
import wpimath

kMaxSpeed = 3.0  # 3 meters per second
kMaxAngularSpeed = math.pi  # 1/2 rotation per second

kInitialPose = wpimath.Pose2d(
    wpimath.Translation2d(1.0, 1.0),
    wpimath.Rotation2d.from_degrees(0.0),
)


class Drivetrain:
    """
    Represents a swerve drive style drivetrain.
    """

    def __init__(self) -> None:
        self.frontLeftLocation = wpimath.Translation2d(0.381, 0.381)
        self.frontRightLocation = wpimath.Translation2d(0.381, -0.381)
        self.backLeftLocation = wpimath.Translation2d(-0.381, 0.381)
        self.backRightLocation = wpimath.Translation2d(-0.381, -0.381)

        self.frontLeft = swervemodule.SwerveModule(1, 2, 0, 1, 2, 3, 1)
        self.frontRight = swervemodule.SwerveModule(3, 4, 4, 5, 6, 7, 2)
        self.backLeft = swervemodule.SwerveModule(5, 6, 8, 9, 10, 11, 3)
        self.backRight = swervemodule.SwerveModule(7, 8, 12, 13, 14, 15, 4)

        self.debugField = wpilib.Field2d()

        self.gyro = wpilib.OnboardIMU(wpilib.OnboardIMU.MountOrientation.FLAT)
        self.simGyro = wpilib.simulation.OnboardIMUSim()
        self._yaw = 0.0

        self.kinematics = wpimath.SwerveDrive4Kinematics(
            self.frontLeftLocation,
            self.frontRightLocation,
            self.backLeftLocation,
            self.backRightLocation,
        )

        self.poseEst = wpimath.SwerveDrive4PoseEstimator(
            self.kinematics,
            self.gyro.get_rotation2d(),
            (
                self.frontLeft.getPosition(),
                self.frontRight.getPosition(),
                self.backLeft.getPosition(),
                self.backRight.getPosition(),
            ),
            wpimath.Pose2d(),
        )

        self.targetChassisVelocities = wpimath.ChassisVelocities()

        self.gyro.reset_yaw()

    def drive(
        self,
        xSpeed: float,
        ySpeed: float,
        rot: float,
        fieldRelative: bool,
        periodSeconds: float,
    ) -> None:
        """
        Method to drive the robot using joystick info.
        :param xSpeed: Speed of the robot in the x direction (forward).
        :param ySpeed: Speed of the robot in the y direction (sideways).
        :param rot: Angular rate of the robot.
        :param fieldRelative: Whether the provided x and y speeds are relative to the field.
        :param periodSeconds: Time
        """
        chassisVelocities = wpimath.ChassisVelocities(xSpeed, ySpeed, rot)
        if fieldRelative:
            chassisVelocities = chassisVelocities.to_robot_relative(
                self.gyro.get_rotation2d()
            )

        chassisVelocities = chassisVelocities.discretize(periodSeconds)
        swerveModuleStates = self.kinematics.desaturate_wheel_velocities(
            self.kinematics.to_swerve_module_velocities(chassisVelocities), kMaxSpeed
        )
        self.frontLeft.setDesiredVelocity(swerveModuleStates[0])
        self.frontRight.setDesiredVelocity(swerveModuleStates[1])
        self.backLeft.setDesiredVelocity(swerveModuleStates[2])
        self.backRight.setDesiredVelocity(swerveModuleStates[3])

        self.targetChassisVelocities = self.kinematics.to_chassis_velocities(
            swerveModuleStates
        )

    def updateOdometry(self) -> None:
        """Updates the field relative position of the robot."""
        self.poseEst.update(
            self.gyro.get_rotation2d(),
            (
                self.frontLeft.getPosition(),
                self.frontRight.getPosition(),
                self.backLeft.getPosition(),
                self.backRight.getPosition(),
            ),
        )

    def addVisionPoseEstimate(self, pose: wpimath.Pose3d, timestamp: float) -> None:
        self.poseEst.add_vision_measurement(pose.to_pose2d(), timestamp)

    def resetPose(self) -> None:
        self.poseEst.reset_position(
            self.gyro.get_rotation2d(),
            (
                self.frontLeft.getPosition(),
                self.frontRight.getPosition(),
                self.backLeft.getPosition(),
                self.backRight.getPosition(),
            ),
            kInitialPose,
        )

    def getModuleVelocities(
        self,
    ) -> tuple[
        wpimath.SwerveModuleVelocity,
        wpimath.SwerveModuleVelocity,
        wpimath.SwerveModuleVelocity,
        wpimath.SwerveModuleVelocity,
    ]:
        return (
            self.frontLeft.getVelocity(),
            self.frontRight.getVelocity(),
            self.backLeft.getVelocity(),
            self.backRight.getVelocity(),
        )

    def getModulePoses(self) -> list[wpimath.Pose2d]:
        p = self.poseEst.get_estimated_position()
        flTrans = wpimath.Transform2d(
            self.frontLeftLocation, self.frontLeft.getAbsoluteHeading()
        )
        frTrans = wpimath.Transform2d(
            self.frontRightLocation, self.frontRight.getAbsoluteHeading()
        )
        blTrans = wpimath.Transform2d(
            self.backLeftLocation, self.backLeft.getAbsoluteHeading()
        )
        brTrans = wpimath.Transform2d(
            self.backRightLocation, self.backRight.getAbsoluteHeading()
        )
        return [
            p.transform_by(flTrans),
            p.transform_by(frTrans),
            p.transform_by(blTrans),
            p.transform_by(brTrans),
        ]

    def getChassisVelocities(self) -> wpimath.ChassisVelocities:
        return self.kinematics.to_chassis_velocities(self.getModuleVelocities())

    def log(self):
        table = "Drive/"

        pose = self.poseEst.get_estimated_position()
        telemetry.log(table + "X", pose.x)
        telemetry.log(table + "Y", pose.y)
        telemetry.log(table + "Heading", pose.rotation().degrees())

        chassisSpeeds = self.getChassisVelocities()
        telemetry.log(table + "VX", chassisSpeeds.vx)
        telemetry.log(table + "VY", chassisSpeeds.vy)
        telemetry.log(table + "Omega Degrees", chassisSpeeds.omega_dps)

        telemetry.log(table + "Target VX", self.targetChassisVelocities.vx)
        telemetry.log(table + "Target VY", self.targetChassisVelocities.vy)
        telemetry.log(
            table + "Target Omega Degrees", self.targetChassisVelocities.omega_dps
        )

        self.frontLeft.log()
        self.frontRight.log()
        self.backLeft.log()
        self.backRight.log()

        self.debugField.get_robot_object().set_pose(
            self.poseEst.get_estimated_position()
        )
        self.debugField.get_object("SwerveModules").set_poses(self.getModulePoses())
        telemetry.log("Drivetrain Debug", self.debugField)

    def simulationPeriodic(self):
        self.frontLeft.simulationPeriodic()
        self.frontRight.simulationPeriodic()
        self.backLeft.simulationPeriodic()
        self.backRight.simulationPeriodic()
        rate = self.getChassisVelocities().omega
        self.simGyro.set_gyro_rate_z(rate)
        self._yaw += rate * 0.02
        self.simGyro.set_yaw(self._yaw)
