package org.openmolecules.fx.viewer3d.collision;

import com.actelion.research.chem.Coordinates;
import com.actelion.research.chem.StereoMolecule;
import com.actelion.research.chem.conf.VDWRadii;
import javafx.geometry.Point3D;
import javafx.scene.transform.NonInvertibleTransformException;
import javafx.scene.transform.Transform;
import org.openmolecules.fx.viewer3d.V3DMolecule;
import org.openmolecules.mesh.SmoothMarchingCubesAlgorithm;

public class V3DCollisionMeshAlgorithm extends SmoothMarchingCubesAlgorithm {
	private static final float PADDING = 1.5f;
	private static final float VOXEL_SIZE = 0.10f;

	private int mGridSizeX,mGridSizeY,mGridSizeZ;
	private float mMinX,mMinY,mMinZ;

	public V3DCollisionMeshAlgorithm(V3DCollisionMesh meshData) {
		super(meshData, VOXEL_SIZE);
	}

	public void build(V3DMolecule ligand, V3DMolecule cavity, float vdwFactor, boolean includeHydrogen) {
		initialize(ligand, includeHydrogen);
		Transform ligandTransform = ligand.getLocalToSceneTransform();
		Transform cavityTransform = cavity.getLocalToSceneTransform();
		Transform t = null;
		try {
			t = cavityTransform.createConcatenation(ligandTransform.createInverse());
		} catch (NonInvertibleTransformException e) {}

		float[] ligandGrid = calculateOccupancy(ligand, 1.0f, includeHydrogen, null);
		float[] collisionGrid = calculateOccupancy(cavity, vdwFactor, includeHydrogen, t);
		for (int i=0; i<ligandGrid.length; i++)
			collisionGrid[i] = Math.max(0.0f, collisionGrid[i] + ligandGrid[i] - 1.0f);

		polygonise(collisionGrid, mGridSizeX, mGridSizeY, mGridSizeZ, 0.5f);
	}

	private void initialize(V3DMolecule v3DLigand, boolean includeHydrogen) {
		StereoMolecule ligand = v3DLigand.getMolecule();
		mMinX = Float.MAX_VALUE;
		mMinY = Float.MAX_VALUE;
		mMinZ = Float.MAX_VALUE;
		float maxX = -Float.MAX_VALUE;
		float maxY = -Float.MAX_VALUE;
		float maxZ = -Float.MAX_VALUE;
		int atomCount = includeHydrogen ? ligand.getAllAtoms() : ligand.getAtoms();
		for (int atom=0; atom<atomCount; atom++) {
			Coordinates c = ligand.getAtomCoordinates(atom);
			if (mMinX > c.x)
				mMinX = (float)c.x;
			if (mMinY > c.y)
				mMinY = (float)c.y;
			if (mMinZ > c.z)
				mMinZ = (float)c.z;
			if (maxX < c.x)
				maxX = (float)c.x;
			if (maxY < c.y)
				maxY = (float)c.y;
			if (maxZ < c.z)
				maxZ = (float)c.z;
		}
		mMinX -= PADDING;
		mMinY -= PADDING;
		mMinZ -= PADDING;
		maxX += PADDING;
		maxY += PADDING;
		maxZ += PADDING;

		// mGridSize values are voxel count in every dimension;
		// NOTE: values are on voxel corners, thus we have mGridSize+1 values in every dimension
		mGridSizeX = 1+(int)((maxX - mMinX) / VOXEL_SIZE);
		mGridSizeY = 1+(int)((maxY - mMinY) / VOXEL_SIZE);
		mGridSizeZ = 1+(int)((maxZ - mMinZ) / VOXEL_SIZE);
		mMinX -= ((mGridSizeX * VOXEL_SIZE) - (maxX - mMinX)) / 2.0f;
		mMinY -= ((mGridSizeY * VOXEL_SIZE) - (maxY - mMinY)) / 2.0f;
		mMinZ -= ((mGridSizeZ * VOXEL_SIZE) - (maxZ - mMinZ)) / 2.0f;

		setOffset(mMinX, mMinY, mMinZ);
	}

	/**
	 * @param v3DMol
	 * @param vdwFactor use e.g. 0.8 to reduce VDW-radii to increase collision tolerance
	 * @return
	 */
	private float[] calculateOccupancy(V3DMolecule v3DMol, float vdwFactor, boolean includeHydrogen, Transform t) {
		float[] grid = new float[(1+mGridSizeX) * (1+mGridSizeY) * (1+mGridSizeZ)];

		StereoMolecule mol = v3DMol.getMolecule();
		int atomCount = includeHydrogen ? mol.getAllAtoms() : mol.getAtoms();
		for (int atom=0; atom<atomCount; atom++) {
			float vdwr = vdwFactor * VDWRadii.getVDWRadius(mol.getAtomicNo(atom));
			float limit = vdwr + VOXEL_SIZE / 2.0f;
			Coordinates c = mol.getAtomCoordinates(atom);
			Point3D p = new Point3D(c.x, c.y, c.z);
			if (t != null)
				p = t.transform(p);
			int ix1 = Math.max(0, 1 + (int)((p.getX() - limit - mMinX) / VOXEL_SIZE));
			int ix2 = Math.min(mGridSizeX, 1 + (int)((p.getX() + limit - mMinX) / VOXEL_SIZE));
			int iy1 = Math.max(0, 1 + (int)((p.getY() - limit - mMinY) / VOXEL_SIZE));
			int iy2 = Math.min(mGridSizeY, 1 + (int)((p.getY() + limit - mMinY) / VOXEL_SIZE));
			int iz1 = Math.max(0, 1 + (int)((p.getZ() - limit - mMinZ) / VOXEL_SIZE));
			int iz2 = Math.min(mGridSizeZ, 1 + (int)((p.getZ() + limit - mMinZ) / VOXEL_SIZE));
			for (int ix=ix1; ix<ix2; ix++) {
				double dx = Math.abs(mMinX + ix * VOXEL_SIZE - p.getX());
				if (dx < limit) {
					for (int iy=iy1; iy<iy2; iy++) {
						double dy = Math.abs(mMinY + iy * VOXEL_SIZE - p.getY());
						if (dy < limit) {
							for (int iz=iz1; iz<iz2; iz++) {
								double dz = Math.abs(mMinZ + iz * VOXEL_SIZE - p.getZ());
								if (dz < limit) {
									float distance = (float)Math.sqrt(dx*dx + dy*dy + dz*dz);
									if (distance < limit) {
										int index = ix * mGridSizeY * mGridSizeZ + iy * mGridSizeZ + iz;
										grid[index] = Math.min(1.0f, Math.max(grid[index], limit - distance));
									}
								}
							}
						}
					}
				}
			}
		}

		return grid;
	}
}
